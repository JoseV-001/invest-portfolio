package com.invest.service;

import com.invest.domain.enums.AssetClass;
import com.invest.domain.enums.CashFlowEntryType;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.DividendStatus;
import com.invest.domain.enums.DividendType;
import com.invest.domain.model.CashFlowEntry;
import com.invest.domain.model.DividendEntry;
import com.invest.dto.DividendEntryRequestDTO;
import com.invest.dto.DividendEntryResponseDTO;
import com.invest.dto.DividendsOverviewDTO;
import com.invest.dto.PortfolioSummaryDTO;
import com.invest.repository.CashFlowEntryRepository;
import com.invest.repository.DividendEntryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DividendServiceTest {

    @Mock
    private DividendEntryRepository dividendEntryRepository;

    @Mock
    private CurrencyService currencyService;

    @Mock
    private PortfolioService portfolioService;

    @Mock
    private CashFlowEntryRepository cashFlowEntryRepository;

    private DividendService dividendService;

    @BeforeEach
    void setUp() {
        dividendService = new DividendService(
                dividendEntryRepository, currencyService, portfolioService, cashFlowEntryRepository);
    }

    @Test
    void shouldConvertUsdDividendToBrlOnCreate() {
        when(currencyService.getUsdToBrlRate()).thenReturn(new BigDecimal("5.500000"));
        when(dividendEntryRepository.save(any(DividendEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        DividendEntryRequestDTO req = new DividendEntryRequestDTO(
                "SCHD", AssetClass.ETFS_US, DividendType.DIVIDEND,
                new BigDecimal("10.00"), CurrencyType.USD, LocalDate.of(2026, 12, 15), DividendStatus.RECEIVED);

        DividendEntryResponseDTO res = dividendService.createEntry(req);

        assertThat(res.amountBrl()).isEqualByComparingTo("55.00");
        assertThat(res.competence()).isEqualTo("2026-12");
    }

    @Test
    void shouldComputeYoCAndSubscriptionCoverageSafely() {
        DividendEntry div = DividendEntry.builder()
                .id(1L).ticker("MXRF11").assetClass(AssetClass.FIIS).dividendType(DividendType.RENDIMENTO)
                .originalAmount(new BigDecimal("100.00")).amountBrl(new BigDecimal("100.00"))
                .currency(CurrencyType.BRL).paymentDate(LocalDate.of(2026, 12, 14))
                .competence("2026-12").status(DividendStatus.RECEIVED).build();

        CashFlowEntry sub = CashFlowEntry.builder()
                .competence("2026-12").description("Spotify + Netflix").category("Assinaturas")
                .entryType(CashFlowEntryType.SUBSCRIPTION).amount(new BigDecimal("200.00"))
                .entryDate(LocalDate.of(2026, 12, 5)).build();

        when(dividendEntryRepository.findByCompetenceInOrderByPaymentDateDescIdDesc(any()))
                .thenReturn(List.of(div));
        when(portfolioService.getPortfolioSummary(1L, false))
                .thenReturn(PortfolioSummaryDTO.builder().totalInvestedBrl(new BigDecimal("2000.00")).build());
        when(cashFlowEntryRepository.findByCompetenceOrderByEntryDateDescIdDesc("2026-12"))
                .thenReturn(List.of(sub));

        DividendsOverviewDTO summary = dividendService.getSummary("2026-12");

        assertThat(summary.receivedMonthBrl()).isEqualByComparingTo("100.00");
        assertThat(summary.yieldOnCostPercent()).isEqualByComparingTo("5.00");
        assertThat(summary.subscriptionCoverage().coveragePercent()).isEqualByComparingTo("50.00");
        assertThat(summary.subscriptionCoverage().remainingToCoverBrl()).isEqualByComparingTo("100.00");
    }

    @Test
    void shouldHandleZeroSubscriptionsAndZeroDividendsWithoutError() {
        when(dividendEntryRepository.findByCompetenceInOrderByPaymentDateDescIdDesc(any())).thenReturn(List.of());
        when(portfolioService.getPortfolioSummary(1L, false))
                .thenReturn(PortfolioSummaryDTO.builder().totalInvestedBrl(BigDecimal.ZERO).build());
        when(cashFlowEntryRepository.findByCompetenceOrderByEntryDateDescIdDesc("2026-12")).thenReturn(List.of());

        DividendsOverviewDTO summary = dividendService.getSummary("2026-12");

        assertThat(summary.yieldOnCostPercent()).isEqualByComparingTo("0.00");
        assertThat(summary.subscriptionCoverage().coveragePercent()).isEqualByComparingTo("0.00");
    }
}
