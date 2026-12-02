package com.invest.service;

import com.invest.domain.enums.AssetClass;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.MarketType;
import com.invest.domain.enums.TransactionType;
import com.invest.domain.model.Asset;
import com.invest.domain.model.Transaction;
import com.invest.provider.bcb.BcbCdiClient;
import com.invest.provider.bcb.BcbCdiClient.DailyCdiRate;
import com.invest.service.FixedIncomeService.CdbValuation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FixedIncomeServiceTest {

    @Mock
    private BcbCdiClient bcbCdiClient;

    private FixedIncomeService fixedIncomeService;

    @BeforeEach
    void setUp() {
        fixedIncomeService = new FixedIncomeService(bcbCdiClient);
    }

    @Test
    void shouldCompoundDailyCdiWithPercentageAndApplyIofAndIrForShortTerm() {
        // Aplicação: R$ 10.000,00 a 105% do CDI por 15 dias corridos (IOF = 50%, IR = 22.5%)
        LocalDate purchaseDate = LocalDate.of(2026, 11, 1);
        LocalDate valuationDate = LocalDate.of(2026, 11, 16);

        // 2 dias úteis de exemplo a 0.05% ao dia -> fatorDia = 1 + (0.0005 * 1.05) = 1.000525
        List<DailyCdiRate> rates = List.of(
                new DailyCdiRate(LocalDate.of(2026, 11, 3), new BigDecimal("0.050000")),
                new DailyCdiRate(LocalDate.of(2026, 11, 4), new BigDecimal("0.050000"))
        );

        CdbValuation result = fixedIncomeService.calculateSingleTranche(
                new BigDecimal("10000.00"),
                purchaseDate,
                new BigDecimal("105.00"),
                rates,
                valuationDate
        );

        // (1.000525)^2 = 1.001050275625 -> bruto = 10010.50; lucro = 10.50
        assertEquals(new BigDecimal("10000.00"), result.investedAmountBrl());
        assertEquals(new BigDecimal("10010.50"), result.grossValueBrl());
        // Dia 15: IOF = 50% de 10.50 = 5.25; base IR = 5.25; IR 22.5% = 1.18 -> líquido = 10010.50 - 5.25 - 1.18 = 10004.07
        assertEquals(new BigDecimal("5.25"), result.iofAmountBrl());
        assertEquals(new BigDecimal("1.18"), result.irAmountBrl());
        assertEquals(new BigDecimal("22.5"), result.irRatePercent());
        assertEquals(new BigDecimal("10004.07"), result.netValueBrl());
    }

    @Test
    void shouldExemptIofAfterThirtyDaysAndUseRegressiveIrBrackets() {
        assertEquals(new BigDecimal("96"), FixedIncomeService.resolveRegressiveIofRatePercent(1));
        assertEquals(new BigDecimal("3"), FixedIncomeService.resolveRegressiveIofRatePercent(29));
        assertEquals(BigDecimal.ZERO, FixedIncomeService.resolveRegressiveIofRatePercent(30));

        assertEquals(new BigDecimal("22.5"), FixedIncomeService.resolveRegressiveIrRatePercent(180));
        assertEquals(new BigDecimal("20.0"), FixedIncomeService.resolveRegressiveIrRatePercent(181));
        assertEquals(new BigDecimal("20.0"), FixedIncomeService.resolveRegressiveIrRatePercent(360));
        assertEquals(new BigDecimal("17.5"), FixedIncomeService.resolveRegressiveIrRatePercent(361));
        assertEquals(new BigDecimal("17.5"), FixedIncomeService.resolveRegressiveIrRatePercent(720));
        assertEquals(new BigDecimal("15.0"), FixedIncomeService.resolveRegressiveIrRatePercent(721));
    }

    @Test
    void shouldHandleZeroDaysOrBcbOutageGracefully() {
        LocalDate purchaseDate = LocalDate.of(2026, 12, 1);

        CdbValuation sameDay = fixedIncomeService.calculateSingleTranche(
                new BigDecimal("2500.00"), purchaseDate, new BigDecimal("100"), List.of(), purchaseDate);
        assertEquals(new BigDecimal("2500.00"), sameDay.grossValueBrl());
        assertEquals(new BigDecimal("2500.00"), sameDay.netValueBrl());

        Asset cdbAsset = Asset.builder()
                .ticker("CDB-MP-105")
                .name("CDB Mercado Pago 105% CDI")
                .assetClass(AssetClass.CASH)
                .market(MarketType.B3)
                .currency(CurrencyType.BRL)
                .cdiPercentage(new BigDecimal("105.00"))
                .purchaseDate(LocalDate.of(2026, 11, 1))
                .investedAmount(new BigDecimal("1000.00"))
                .build();

        Transaction buy = Transaction.builder()
                .asset(cdbAsset)
                .type(TransactionType.BUY)
                .quantity(BigDecimal.ONE)
                .unitPrice(new BigDecimal("1000.00"))
                .totalAmount(new BigDecimal("1000.00"))
                .currency(CurrencyType.BRL)
                .transactionDate(LocalDate.of(2026, 11, 1).atStartOfDay().toInstant(ZoneOffset.UTC))
                .purchaseDate(LocalDate.of(2026, 11, 1))
                .cdiPercentage(new BigDecimal("105.00"))
                .investedAmount(new BigDecimal("1000.00"))
                .broker("Mercado Pago")
                .build();

        when(bcbCdiClient.fetchDailyCdiRates(any(), any())).thenThrow(new RuntimeException("BCB timeout"));

        CdbValuation fallback = fixedIncomeService.calculatePositionValuation(
                cdbAsset, List.of(buy), LocalDate.of(2026, 12, 1));
        assertEquals(new BigDecimal("1000.00"), fallback.grossValueBrl());
        assertEquals(new BigDecimal("1000.00"), fallback.netValueBrl());
    }

    @Test
    void shouldApplyFifoOnPartialRedemption() {
        LocalDate p1 = LocalDate.of(2025, 1, 10);
        LocalDate p2 = LocalDate.of(2026, 6, 10);
        Asset cdbAsset = Asset.builder()
                .ticker("CDB-INTER-100")
                .name("CDB Banco Inter 100% CDI")
                .assetClass(AssetClass.CASH)
                .market(MarketType.B3)
                .currency(CurrencyType.BRL)
                .cdiPercentage(new BigDecimal("100.00"))
                .build();

        Transaction buy1 = Transaction.builder()
                .asset(cdbAsset).type(TransactionType.BUY)
                .quantity(BigDecimal.ONE).unitPrice(new BigDecimal("1000.00")).totalAmount(new BigDecimal("1000.00"))
                .currency(CurrencyType.BRL)
                .transactionDate(p1.atStartOfDay().toInstant(ZoneOffset.UTC))
                .purchaseDate(p1).cdiPercentage(new BigDecimal("100.00")).investedAmount(new BigDecimal("1000.00"))
                .broker("Banco Inter").build();
        Transaction buy2 = Transaction.builder()
                .asset(cdbAsset).type(TransactionType.BUY)
                .quantity(BigDecimal.ONE).unitPrice(new BigDecimal("2000.00")).totalAmount(new BigDecimal("2000.00"))
                .currency(CurrencyType.BRL)
                .transactionDate(p2.atStartOfDay().toInstant(ZoneOffset.UTC))
                .purchaseDate(p2).cdiPercentage(new BigDecimal("100.00")).investedAmount(new BigDecimal("2000.00"))
                .broker("Banco Inter").build();
        Transaction sell = Transaction.builder()
                .asset(cdbAsset).type(TransactionType.SELL)
                .quantity(BigDecimal.ONE).unitPrice(new BigDecimal("1200.00")).totalAmount(new BigDecimal("1200.00"))
                .currency(CurrencyType.BRL)
                .transactionDate(LocalDate.of(2026, 7, 1).atStartOfDay().toInstant(ZoneOffset.UTC))
                .purchaseDate(LocalDate.of(2026, 7, 1)).investedAmount(new BigDecimal("1200.00"))
                .broker("Banco Inter").build();

        ArrayList<DailyCdiRate> rates = new ArrayList<>();
        rates.add(new DailyCdiRate(LocalDate.of(2026, 6, 15), new BigDecimal("0.050000")));
        when(bcbCdiClient.fetchDailyCdiRates(any(), any())).thenReturn(rates);

        CdbValuation valuation = fixedIncomeService.calculatePositionValuation(
                cdbAsset, List.of(buy1, buy2, sell), LocalDate.of(2026, 8, 1));

        // 1000 do aporte 1 resgatado + 200 do aporte 2 -> sobra 1800.00 desde p2
        assertEquals(new BigDecimal("1800.00"), valuation.investedAmountBrl());
        assertEquals(p2, valuation.purchaseDate());
        // Rendimento de 1 dia útil a 0.05%: 1800 * 1.0005 = 1800.90
        assertEquals(new BigDecimal("1800.90"), valuation.grossValueBrl());
    }
}
