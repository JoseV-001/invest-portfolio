package com.invest.service;

import com.invest.domain.enums.CashFlowEntryStatus;
import com.invest.domain.enums.CashFlowEntryType;
import com.invest.domain.enums.MarketType;
import com.invest.domain.model.CashFlowEntry;
import com.invest.dto.*;
import com.invest.repository.AssetRepository;
import com.invest.repository.CashFlowEntryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class TradingAgentsClientService {

    private static final Logger log = LoggerFactory.getLogger(TradingAgentsClientService.class);
    private static final ZoneId BRT = ZoneId.of("America/Sao_Paulo");
    private static final Pattern B3_TICKER_PATTERN = Pattern.compile("^[A-Z]{4}(3|4|5|6|11|34)$");
    private static final BigDecimal ZERO_2 = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final RestClient restClient;
    private final PortfolioService portfolioService;
    private final AssetRepository assetRepository;
    private final CashFlowService cashFlowService;
    private final CashFlowEntryRepository cashFlowEntryRepository;

    @Autowired
    public TradingAgentsClientService(
            RestClient.Builder builder,
            PortfolioService portfolioService,
            AssetRepository assetRepository,
            CashFlowService cashFlowService,
            CashFlowEntryRepository cashFlowEntryRepository,
            @Value("${app.trading-agents.base-url:http://localhost:8000}") String baseUrl,
            @Value("${app.trading-agents.connect-timeout-seconds:10}") int connectTimeoutSeconds,
            @Value("${app.trading-agents.read-timeout-seconds:180}") int readTimeoutSeconds) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(Math.max(2, connectTimeoutSeconds)));
        requestFactory.setReadTimeout(Duration.ofSeconds(Math.max(15, readTimeoutSeconds)));

        this.restClient = builder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
        this.portfolioService = portfolioService;
        this.assetRepository = assetRepository;
        this.cashFlowService = cashFlowService;
        this.cashFlowEntryRepository = cashFlowEntryRepository;
    }

    public AiChatResponseDTO chatWithCopilot(Long userId, AiChatRequestDTO request) {
        Map<String, Object> payload = buildChatPayload(userId, request);

        try {
            AiChatResponseDTO response = restClient.post()
                    .uri("/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(AiChatResponseDTO.class);

            if (response == null || response.getReply() == null) {
                throw new IllegalStateException("Resposta vazia recebida do Copiloto TradingAgents.");
            }
            return response;
        } catch (HttpStatusCodeException ex) {
            log.warn("Erro HTTP {} ao consultar /api/chat do TradingAgents: {}", ex.getStatusCode().value(), ex.getResponseBodyAsString());
            throw new IllegalStateException("Falha ao consultar Copiloto IA (HTTP " + ex.getStatusCode().value() + ").", ex);
        } catch (ResourceAccessException ex) {
            log.warn("TradingAgents API inacessível em /api/chat: {}", ex.getMessage());
            throw new IllegalStateException("Serviço TradingAgents (porta 8000) está inacessível no momento.", ex);
        }
    }

    public AiAnalysisResponseDTO analyzeTicker(String rawTicker, AiAnalyzeRequestDTO request) {
        String normalizedTicker = normalizeTickerForTradingAgents(rawTicker);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ticker", normalizedTicker);
        if (request != null) {
            if (request.getDate() != null && !request.getDate().isBlank()) {
                payload.put("date", request.getDate().trim());
            }
            if (request.getAnalysts() != null && !request.getAnalysts().isEmpty()) {
                payload.put("analysts", request.getAnalysts());
            }
            if (request.getFast() != null) {
                payload.put("fast", request.getFast());
            }
        }

        try {
            AiAnalysisResponseDTO response = restClient.post()
                    .uri("/api/analyze")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(AiAnalysisResponseDTO.class);

            if (response == null) {
                throw new IllegalStateException("Resposta vazia recebida da análise multi-agente.");
            }
            return response;
        } catch (HttpStatusCodeException ex) {
            log.warn("Erro HTTP {} ao consultar /api/analyze do TradingAgents para {}: {}",
                    ex.getStatusCode().value(), normalizedTicker, ex.getResponseBodyAsString());
            throw new IllegalStateException("Falha na análise multi-agente para " + normalizedTicker + " (HTTP " + ex.getStatusCode().value() + ").", ex);
        } catch (ResourceAccessException ex) {
            log.warn("TradingAgents API inacessível em /api/analyze: {}", ex.getMessage());
            throw new IllegalStateException("Serviço TradingAgents (porta 8000) está inacessível ou excedeu o tempo limite.", ex);
        }
    }

    String normalizeTickerForTradingAgents(String rawTicker) {
        if (rawTicker == null || rawTicker.isBlank()) {
            throw new IllegalArgumentException("Ticker é obrigatório para análise.");
        }
        String clean = rawTicker.trim().toUpperCase();
        if (clean.contains(".") || clean.contains("-") || clean.startsWith("^")) {
            return clean;
        }
        boolean isB3InPortfolio = assetRepository.findByTicker(clean)
                .map(asset -> asset.getMarket() == MarketType.B3)
                .orElseGet(() -> B3_TICKER_PATTERN.matcher(clean).matches());

        return isB3InPortfolio ? clean + ".SA" : clean;
    }

    Map<String, Object> buildChatPayload(Long userId, AiChatRequestDTO request) {
        PortfolioSummaryDTO summary = portfolioService.getPortfolioSummaryForUser(userId, request.getPortfolioId(), false);

        YearMonth competenceYm = resolveTargetCompetence(request.getCompetence());
        CashFlowSummaryDTO cashFlowSummary = cashFlowService.getSummary(userId, competenceYm.toString(), true);
        List<Map<String, Object>> upcoming3Months = buildUpcomingCommitments(userId, competenceYm, cashFlowSummary);
        String cashFlowBlock = buildCashFlowPromptBlock(cashFlowSummary, upcoming3Months);

        Map<String, Object> portfolioContext = buildPortfolioContext(summary, cashFlowSummary, upcoming3Months, cashFlowBlock);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("message", request.getMessage());
        payload.put("history", request.getHistory() != null ? request.getHistory() : List.of());
        payload.put("portfolio_context", portfolioContext);
        if (request.getModel() != null && !request.getModel().isBlank()) {
            payload.put("model", request.getModel().trim());
        }
        return payload;
    }

    private YearMonth resolveTargetCompetence(String rawCompetence) {
        if (rawCompetence == null || rawCompetence.isBlank()) {
            return YearMonth.now(BRT);
        }
        try {
            return YearMonth.parse(rawCompetence.trim());
        } catch (DateTimeParseException ex) {
            return YearMonth.now(BRT);
        }
    }

    private Map<String, Object> buildPortfolioContext(
            PortfolioSummaryDTO summary,
            CashFlowSummaryDTO cashFlowSummary,
            List<Map<String, Object>> upcoming3Months,
            String cashFlowBlock) {
        BigDecimal totalGross = summary.getTotalGrossEquityBrl() != null ? summary.getTotalGrossEquityBrl() : BigDecimal.ZERO;
        BigDecimal b3Brl = summary.getTotalEquityB3Brl() != null ? summary.getTotalEquityB3Brl() : BigDecimal.ZERO;
        BigDecimal nomadBrl = summary.getTotalEquityNomadBrl() != null ? summary.getTotalEquityNomadBrl() : BigDecimal.ZERO;

        BigDecimal b3ExposurePct = totalGross.compareTo(BigDecimal.ZERO) > 0
                ? b3Brl.multiply(BigDecimal.valueOf(100)).divide(totalGross, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal usdExposurePct = totalGross.compareTo(BigDecimal.ZERO) > 0
                ? nomadBrl.multiply(BigDecimal.valueOf(100)).divide(totalGross, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        Map<String, Object> fxAndMarketSplit = new LinkedHashMap<>();
        fxAndMarketSplit.put("b3EquityBrl", b3Brl);
        fxAndMarketSplit.put("b3SharePercent", b3ExposurePct);
        fxAndMarketSplit.put("nomadEquityUsd", summary.getTotalEquityNomadUsd());
        fxAndMarketSplit.put("nomadEquityBrl", nomadBrl);
        fxAndMarketSplit.put("usdExchangeExposurePercent", usdExposurePct);

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("portfolioId", summary.getPortfolioId());
        context.put("portfolioName", summary.getPortfolioName());
        context.put("usdBrlRate", summary.getCurrentUsdBrlRate());
        context.put("lastUpdatedAt", summary.getLastUpdatedAt());
        context.put("totalInvestedBrl", summary.getTotalInvestedBrl());
        context.put("totalGrossEquityBrl", totalGross);
        context.put("totalGrossEquityUsd", summary.getTotalGrossEquityUsd());
        context.put("totalProfitLossBrl", summary.getTotalProfitLossBrl());
        context.put("totalReturnPercent", summary.getTotalReturnPercent());
        context.put("marketAndCurrencyExposure", fxAndMarketSplit);
        context.put("allocationByClassPercent", summary.getAllocationByClassPercent());
        context.put("allocationByClassBrl", summary.getAllocationByClassBrl());
        context.put("positions", summary.getPositions());
        context.put("fluxoMensal", buildCashFlowContextMap(cashFlowSummary, upcoming3Months));
        context.put("fluxoMensalTexto", cashFlowBlock);
        return context;
    }

    private Map<String, Object> buildCashFlowContextMap(
            CashFlowSummaryDTO cf,
            List<Map<String, Object>> upcoming3Months) {
        Map<String, Object> cfMap = new LinkedHashMap<>();
        cfMap.put("competence", cf.competence());
        cfMap.put("totalIncomeBrl", nz(cf.totalIncome()));
        cfMap.put("totalExpensesBrl", nz(cf.totalExpenses()));
        cfMap.put("fixedExpensesBrl", nz(cf.fixedExpenses()));
        cfMap.put("variableExpensesBrl", nz(cf.variableExpenses()));
        cfMap.put("subscriptionsTotalBrl", nz(cf.subscriptionsTotal()));
        cfMap.put("totalInvestedPortfolioBrl", nz(cf.totalInvested()));
        cfMap.put("freeBalanceBrl", nz(cf.freeBalance()));
        cfMap.put("balanceAfterInvestmentsBrl", nz(cf.balanceAfterInvestments()));
        cfMap.put("commitmentPercent", nz(cf.commitmentPercent()));
        if (cf.budgetAlert() != null) {
            cfMap.put("budgetAlertLevel", cf.budgetAlert().level().name());
            cfMap.put("budgetAlertMessage", cf.budgetAlert().message());
        }

        List<Map<String, Object>> entriesList = new ArrayList<>();
        if (cf.entries() != null) {
            for (CashFlowEntryResponseDTO e : cf.entries()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("date", e.entryDate() != null ? e.entryDate().toString() : null);
                row.put("description", e.description());
                row.put("category", e.category());
                row.put("entryType", e.entryType() != null ? e.entryType().name() : null);
                row.put("amountBrl", nz(e.amount()));
                row.put("status", e.status() != null ? e.status().name() : null);
                row.put("recurring", e.recurring());
                if (e.installmentNumber() != null && e.totalInstallments() != null) {
                    row.put("installment", e.installmentNumber() + "/" + e.totalInstallments());
                }
                entriesList.add(row);
            }
        }
        cfMap.put("entries", entriesList);
        cfMap.put("upcoming3MonthsCommitments", upcoming3Months);
        return cfMap;
    }

    private List<Map<String, Object>> buildUpcomingCommitments(Long userId, YearMonth baseYm, CashFlowSummaryDTO baseSummary) {
        List<String> futureComps = List.of(
                baseYm.plusMonths(1).toString(),
                baseYm.plusMonths(2).toString(),
                baseYm.plusMonths(3).toString()
        );
        List<CashFlowEntry> futureEntries = cashFlowEntryRepository
                .findByUserIdAndCompetenceInOrderByCompetenceAscEntryDateAsc(userId, futureComps);

        Map<String, List<CashFlowEntry>> byComp = new HashMap<>();
        for (CashFlowEntry entry : futureEntries) {
            byComp.computeIfAbsent(entry.getCompetence(), k -> new ArrayList<>()).add(entry);
        }

        BigDecimal baselineIncome = nz(baseSummary.totalIncome());
        BigDecimal activeRecurringFromBase = ZERO_2;
        if (baseSummary.entries() != null) {
            activeRecurringFromBase = baseSummary.entries().stream()
                    .filter(e -> e.entryType() != CashFlowEntryType.INCOME)
                    .filter(e -> e.recurring() && e.activeRecurrence())
                    .map(CashFlowEntryResponseDTO::amount)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
        }

        List<Map<String, Object>> projection = new ArrayList<>(3);
        for (String comp : futureComps) {
            List<CashFlowEntry> entries = byComp.getOrDefault(comp, List.of());

            BigDecimal monthIncome = entries.stream()
                    .filter(e -> e.getEntryType() == CashFlowEntryType.INCOME)
                    .map(CashFlowEntry::getAmount)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal estimatedIncome = monthIncome.compareTo(BigDecimal.ZERO) > 0 ? monthIncome : baselineIncome;

            BigDecimal installmentsTotal = ZERO_2;
            BigDecimal otherScheduledExpenses = ZERO_2;
            List<String> scheduledInstallmentsDesc = new ArrayList<>();
            boolean hasRecurringCloned = false;

            for (CashFlowEntry e : entries) {
                if (e.getEntryType() == CashFlowEntryType.INCOME) {
                    continue;
                }
                BigDecimal amt = nz(e.getAmount());
                if (Boolean.TRUE.equals(e.getRecurring())) {
                    hasRecurringCloned = true;
                }
                boolean isInstallment = e.getInstallmentGroupId() != null
                        || (e.getTotalInstallments() != null && e.getTotalInstallments() > 1);
                if (isInstallment) {
                    installmentsTotal = installmentsTotal.add(amt).setScale(2, RoundingMode.HALF_UP);
                    String desc = e.getDescription() != null ? e.getDescription() : "Parcela";
                    boolean alreadyLabeled = desc.endsWith("/" + e.getTotalInstallments() + ")");
                    String parcelSuffix = (!alreadyLabeled && e.getInstallmentNumber() != null && e.getTotalInstallments() != null)
                            ? " (" + e.getInstallmentNumber() + "/" + e.getTotalInstallments() + ")"
                            : "";
                    scheduledInstallmentsDesc.add(desc + parcelSuffix + ": R$ " + amt.toPlainString());
                } else {
                    otherScheduledExpenses = otherScheduledExpenses.add(amt).setScale(2, RoundingMode.HALF_UP);
                }
            }

            BigDecimal projectedRecurring = hasRecurringCloned ? ZERO_2 : activeRecurringFromBase;
            BigDecimal totalCommitted = installmentsTotal
                    .add(otherScheduledExpenses)
                    .add(projectedRecurring)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal projectedFree = estimatedIncome.subtract(totalCommitted).setScale(2, RoundingMode.HALF_UP);

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("competence", comp);
            row.put("estimatedIncomeBrl", estimatedIncome);
            row.put("scheduledInstallmentsBrl", installmentsTotal);
            row.put("otherScheduledExpensesBrl", otherScheduledExpenses);
            row.put("projectedActiveRecurrencesBrl", projectedRecurring);
            row.put("totalCommittedExpensesBrl", totalCommitted);
            row.put("projectedFreeBalanceBrl", projectedFree);
            row.put("scheduledInstallmentItems", scheduledInstallmentsDesc);
            projection.add(row);
        }
        return projection;
    }

    String buildCashFlowPromptBlock(CashFlowSummaryDTO cf, List<Map<String, Object>> upcoming3Months) {
        StringBuilder sb = new StringBuilder();
        sb.append("FLUXO MENSAL E ORÇAMENTO (Competência ").append(cf.competence()).append(")\n");
        sb.append("- Renda Mensal: R$ ").append(nz(cf.totalIncome()).toPlainString()).append("\n");
        sb.append("- Gastos Totais: R$ ").append(nz(cf.totalExpenses()).toPlainString())
                .append(" (Fixos: R$ ").append(nz(cf.fixedExpenses()).toPlainString())
                .append(" | Variáveis: R$ ").append(nz(cf.variableExpenses()).toPlainString())
                .append(" | Assinaturas: R$ ").append(nz(cf.subscriptionsTotal()).toPlainString()).append(")\n");
        sb.append("- Aportes na Carteira no mês: R$ ").append(nz(cf.totalInvested()).toPlainString()).append("\n");
        sb.append("- Sobra Livre (Renda - Gastos): R$ ").append(nz(cf.freeBalance()).toPlainString()).append("\n");
        sb.append("- Comprometimento da Renda: ").append(nz(cf.commitmentPercent()).toPlainString()).append("%");
        if (cf.budgetAlert() != null) {
            sb.append(" [").append(cf.budgetAlert().level().name()).append("] — ")
                    .append(cf.budgetAlert().message());
        }
        sb.append("\n\nLançamentos da competência ").append(cf.competence()).append(":\n");
        if (cf.entries() == null || cf.entries().isEmpty()) {
            sb.append("- Nenhum lançamento cadastrado ainda nesta competência (R$ 0,00).\n");
        } else {
            for (CashFlowEntryResponseDTO e : cf.entries()) {
                sb.append("- ")
                        .append(e.entryDate() != null ? e.entryDate().toString() : "sem-data")
                        .append(" | ").append(e.description())
                        .append(" | Cat: ").append(e.category())
                        .append(" | Tipo: ").append(e.entryType() != null ? e.entryType().name() : "?")
                        .append(" | R$ ").append(nz(e.amount()).toPlainString())
                        .append(" | Status: ").append(e.status() != null ? e.status().name() : CashFlowEntryStatus.PENDING.name());
                if (e.installmentNumber() != null && e.totalInstallments() != null) {
                    sb.append(" | Parcela ").append(e.installmentNumber()).append("/").append(e.totalInstallments());
                } else if (e.recurring()) {
                    sb.append(" | Recorrente mensal");
                }
                sb.append("\n");
            }
        }

        sb.append("\nCompromissos já agendados nos próximos 3 meses (M+1 a M+3):\n");
        for (Map<String, Object> m : upcoming3Months) {
            sb.append("- ").append(m.get("competence"))
                    .append(": Parcelas futuras R$ ").append(m.get("scheduledInstallmentsBrl"))
                    .append(" | Outras despesas lançadas R$ ").append(m.get("otherScheduledExpensesBrl"))
                    .append(" | Recorrências ativas projetadas R$ ").append(m.get("projectedActiveRecurrencesBrl"))
                    .append(" | Total comprometido R$ ").append(m.get("totalCommittedExpensesBrl"))
                    .append(" | Sobra livre projetada R$ ").append(m.get("projectedFreeBalanceBrl"))
                    .append("\n");
        }
        return sb.toString();
    }

    private BigDecimal nz(BigDecimal v) {
        return v != null ? v.setScale(2, RoundingMode.HALF_UP) : ZERO_2;
    }
}
