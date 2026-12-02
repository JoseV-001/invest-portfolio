package com.invest.service;

import com.invest.domain.enums.TransactionType;
import com.invest.domain.model.Asset;
import com.invest.domain.model.Transaction;
import com.invest.provider.bcb.BcbCdiClient;
import com.invest.provider.bcb.BcbCdiClient.DailyCdiRate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Motor de marcação a mercado para Renda Fixa pós-fixada (CDB atrelado ao CDI).
 * Acumula juros compostos diários pela Série 12 do BCB e estima IOF (primeiros 29 dias)
 * e IR regressivo conforme dias corridos desde a aplicação.
 */
@Service
public class FixedIncomeService {

    private static final Logger log = LoggerFactory.getLogger(FixedIncomeService.class);
    private static final ZoneId BRT = ZoneId.of("America/Sao_Paulo");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final int FACTOR_SCALE = 12;

    /** Tabela regressiva oficial de IOF (dias corridos 1 a 29; 0% a partir do 30º dia). */
    private static final int[] IOF_TABLE_BY_DAY = {
            0, 96, 93, 90, 86, 83, 80, 76, 73, 70, 66,
            63, 60, 56, 53, 50, 46, 43, 40, 36, 33,
            30, 26, 23, 20, 16, 13, 10, 6, 3
    };

    private final BcbCdiClient bcbCdiClient;

    public FixedIncomeService(BcbCdiClient bcbCdiClient) {
        this.bcbCdiClient = bcbCdiClient;
    }

    public void evictCdiCache() {
        bcbCdiClient.evictCache();
    }

    /**
     * Consolida todas as transações ativas de um CDB (compras menos resgates em FIFO) até valuationDate.
     */
    public CdbValuation calculatePositionValuation(Asset asset, List<Transaction> transactions, LocalDate valuationDate) {
        List<CdbTranche> activeTranches = buildActiveTranchesFifo(asset, transactions, valuationDate);
        if (activeTranches.isEmpty()) {
            return CdbValuation.zero();
        }

        LocalDate earliestDate = activeTranches.stream()
                .map(CdbTranche::purchaseDate)
                .min(LocalDate::compareTo)
                .orElse(valuationDate);

        List<DailyCdiRate> cdiRates = loadCdiRatesSafely(earliestDate, valuationDate.minusDays(1));
        return valueTranchesWithRates(activeTranches, cdiRates, valuationDate);
    }

    /**
     * Valora uma lista de aportes já conhecida usando uma série CDI pré-carregada (útil em séries temporais).
     */
    public CdbValuation valueTranchesWithRates(
            List<CdbTranche> tranches,
            List<DailyCdiRate> cdiRates,
            LocalDate valuationDate) {

        BigDecimal totalInvested = BigDecimal.ZERO;
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalIof = BigDecimal.ZERO;
        BigDecimal totalIr = BigDecimal.ZERO;
        BigDecimal weightedCdiPct = BigDecimal.ZERO;
        LocalDate earliestDate = null;
        long maxElapsedDays = 0;

        for (CdbTranche tranche : tranches) {
            if (tranche.principalBrl().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            CdbValuation single = calculateSingleTranche(
                    tranche.principalBrl(), tranche.purchaseDate(), tranche.cdiPercentage(), cdiRates, valuationDate);

            totalInvested = totalInvested.add(single.investedAmountBrl());
            totalGross = totalGross.add(single.grossValueBrl());
            totalIof = totalIof.add(single.iofAmountBrl());
            totalIr = totalIr.add(single.irAmountBrl());
            weightedCdiPct = weightedCdiPct.add(tranche.cdiPercentage().multiply(single.investedAmountBrl()));

            if (earliestDate == null || tranche.purchaseDate().isBefore(earliestDate)) {
                earliestDate = tranche.purchaseDate();
            }
            maxElapsedDays = Math.max(maxElapsedDays, single.elapsedDays());
        }

        if (totalInvested.compareTo(BigDecimal.ZERO) <= 0) {
            return CdbValuation.zero();
        }

        BigDecimal netValue = totalGross.subtract(totalIof).subtract(totalIr)
                .setScale(FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP);
        BigDecimal effectiveIrRate = resolveRegressiveIrRatePercent(maxElapsedDays);
        BigDecimal avgCdiPct = weightedCdiPct.divide(totalInvested, 2, RoundingMode.HALF_UP);

        return new CdbValuation(
                totalInvested.setScale(FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP),
                totalGross.setScale(FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP),
                netValue,
                totalIof.setScale(FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP),
                totalIr.setScale(FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP),
                effectiveIrRate,
                avgCdiPct,
                earliestDate,
                maxElapsedDays
        );
    }

    /**
     * Calcula saldo bruto composto e imposto líquido (IOF + IR regressivo) de uma aplicação individual em CDB.
     */
    public CdbValuation calculateSingleTranche(
            BigDecimal principalBrl,
            LocalDate purchaseDate,
            BigDecimal cdiPercentage,
            List<DailyCdiRate> cdiRates,
            LocalDate valuationDate) {

        if (principalBrl == null || principalBrl.compareTo(BigDecimal.ZERO) <= 0) {
            return CdbValuation.zero();
        }

        BigDecimal safePrincipal = principalBrl.setScale(FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP);
        LocalDate effectivePurchase = purchaseDate != null ? purchaseDate : valuationDate;
        BigDecimal safeCdiPct = cdiPercentage != null ? cdiPercentage : HUNDRED;

        long elapsedDays = Math.max(0L, ChronoUnit.DAYS.between(effectivePurchase, valuationDate));
        if (elapsedDays == 0L || cdiRates == null || cdiRates.isEmpty()) {
            return new CdbValuation(
                    safePrincipal, safePrincipal, safePrincipal,
                    BigDecimal.ZERO.setScale(FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP),
                    resolveRegressiveIrRatePercent(elapsedDays),
                    safeCdiPct,
                    effectivePurchase,
                    elapsedDays
            );
        }

        BigDecimal factor = BigDecimal.ONE;
        BigDecimal cdiMultiplier = safeCdiPct.divide(HUNDRED, 10, RoundingMode.HALF_UP);

        for (DailyCdiRate rate : cdiRates) {
            // Acumula do dia da aplicação até D-1 em relação à data de avaliação
            if (!rate.date().isBefore(effectivePurchase) && rate.date().isBefore(valuationDate)) {
                BigDecimal dailyFactor = BigDecimal.ONE.add(
                        rate.dailyRatePercent()
                                .divide(HUNDRED, FACTOR_SCALE, RoundingMode.HALF_UP)
                                .multiply(cdiMultiplier)
                );
                factor = factor.multiply(dailyFactor).setScale(FACTOR_SCALE, RoundingMode.HALF_UP);
            }
        }

        BigDecimal grossValue = principalBrl.multiply(factor)
                .setScale(FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP);
        BigDecimal grossProfit = grossValue.subtract(safePrincipal).max(BigDecimal.ZERO);

        BigDecimal iofRatePct = resolveRegressiveIofRatePercent(elapsedDays);
        BigDecimal iofAmount = grossProfit.multiply(iofRatePct)
                .divide(HUNDRED, FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP);

        BigDecimal irBase = grossProfit.subtract(iofAmount).max(BigDecimal.ZERO);
        BigDecimal irRatePct = resolveRegressiveIrRatePercent(elapsedDays);
        BigDecimal irAmount = irBase.multiply(irRatePct)
                .divide(HUNDRED, FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP);

        BigDecimal netValue = grossValue.subtract(iofAmount).subtract(irAmount)
                .setScale(FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP);

        return new CdbValuation(
                safePrincipal,
                grossValue,
                netValue,
                iofAmount,
                irAmount,
                irRatePct,
                safeCdiPct,
                effectivePurchase,
                elapsedDays
        );
    }

    public List<DailyCdiRate> loadCdiRatesSafely(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null || startDate.isAfter(endDate)) {
            return List.of();
        }
        try {
            return bcbCdiClient.fetchDailyCdiRates(startDate, endDate);
        } catch (Exception ex) {
            log.warn("Falha ao consultar CDI no BCB ({} a {}): {}. Mantendo saldo principal sem rendimento adicional.",
                    startDate, endDate, ex.getMessage());
            return List.of();
        }
    }

    /**
     * Constrói aportes líquidos ativos até {@code valuationDate} aplicando baixa FIFO sobre resgates.
     */
    public List<CdbTranche> buildActiveTranchesFifo(Asset asset, List<Transaction> transactions, LocalDate valuationDate) {
        List<Transaction> sorted = transactions.stream()
                .filter(tx -> tx.getType() == TransactionType.BUY || tx.getType() == TransactionType.SELL)
                .sorted(Comparator.comparing(Transaction::getTransactionDate))
                .toList();

        List<CdbTranche> fifo = new ArrayList<>();
        for (Transaction tx : sorted) {
            LocalDate txDate = resolvePurchaseDate(asset, tx);
            if (txDate.isAfter(valuationDate)) {
                continue;
            }
            if (tx.getType() == TransactionType.BUY) {
                BigDecimal principal = resolvePrincipalBrl(tx);
                BigDecimal cdiPct = tx.getCdiPercentage() != null ? tx.getCdiPercentage() : asset.getCdiPercentage();
                if (cdiPct == null) {
                    cdiPct = HUNDRED;
                }
                fifo.add(new CdbTranche(principal, txDate, cdiPct));
            } else if (tx.getType() == TransactionType.SELL) {
                BigDecimal remainingToRedeem = resolvePrincipalBrl(tx);
                int idx = 0;
                while (remainingToRedeem.compareTo(BigDecimal.ZERO) > 0 && idx < fifo.size()) {
                    CdbTranche current = fifo.get(idx);
                    if (current.principalBrl().compareTo(remainingToRedeem) <= 0) {
                        remainingToRedeem = remainingToRedeem.subtract(current.principalBrl());
                        fifo.set(idx, new CdbTranche(BigDecimal.ZERO, current.purchaseDate(), current.cdiPercentage()));
                        idx++;
                    } else {
                        fifo.set(idx, new CdbTranche(
                                current.principalBrl().subtract(remainingToRedeem),
                                current.purchaseDate(),
                                current.cdiPercentage()
                        ));
                        remainingToRedeem = BigDecimal.ZERO;
                    }
                }
            }
        }
        return fifo.stream()
                .filter(t -> t.principalBrl().compareTo(BigDecimal.ZERO) > 0)
                .toList();
    }

    public static BigDecimal resolveRegressiveIofRatePercent(long elapsedDays) {
        if (elapsedDays <= 0 || elapsedDays >= IOF_TABLE_BY_DAY.length) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(IOF_TABLE_BY_DAY[(int) elapsedDays]);
    }

    public static BigDecimal resolveRegressiveIrRatePercent(long elapsedDays) {
        if (elapsedDays <= 180) {
            return new BigDecimal("22.5");
        }
        if (elapsedDays <= 360) {
            return new BigDecimal("20.0");
        }
        if (elapsedDays <= 720) {
            return new BigDecimal("17.5");
        }
        return new BigDecimal("15.0");
    }

    private LocalDate resolvePurchaseDate(Asset asset, Transaction tx) {
        if (tx.getPurchaseDate() != null) {
            return tx.getPurchaseDate();
        }
        if (tx.getTransactionDate() != null) {
            return tx.getTransactionDate().atZone(BRT).toLocalDate();
        }
        return asset.getPurchaseDate() != null ? asset.getPurchaseDate() : LocalDate.now(BRT);
    }

    private BigDecimal resolvePrincipalBrl(Transaction tx) {
        if (tx.getInvestedAmount() != null && tx.getInvestedAmount().compareTo(BigDecimal.ZERO) > 0) {
            return tx.getInvestedAmount();
        }
        if (tx.getTotalAmount() != null && tx.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
            return tx.getTotalAmount();
        }
        return tx.getQuantity().multiply(tx.getUnitPrice());
    }

    public record CdbTranche(BigDecimal principalBrl, LocalDate purchaseDate, BigDecimal cdiPercentage) {}

    public record CdbValuation(
            BigDecimal investedAmountBrl,
            BigDecimal grossValueBrl,
            BigDecimal netValueBrl,
            BigDecimal iofAmountBrl,
            BigDecimal irAmountBrl,
            BigDecimal irRatePercent,
            BigDecimal cdiPercentage,
            LocalDate purchaseDate,
            long elapsedDays
    ) {
        public static CdbValuation zero() {
            BigDecimal z = BigDecimal.ZERO.setScale(FinancialMathEngine.DISPLAY_SCALE, RoundingMode.HALF_UP);
            return new CdbValuation(z, z, z, z, z, new BigDecimal("22.5"), HUNDRED, null, 0L);
        }
    }
}
