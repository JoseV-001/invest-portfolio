package com.invest.service;

import com.invest.domain.enums.CurrencyType;
import com.invest.dto.PortfolioBenchmarkResponseDTO;
import com.invest.dto.PortfolioEvolutionPointDTO;
import com.invest.provider.bcb.BcbCdiClient;
import com.invest.provider.bcb.BcbCdiClient.DailyCdiRate;
import com.invest.repository.CurrencyExchangeRateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BenchmarkServiceTest {

    @Mock
    private AnalyticsService analyticsService;

    @Mock
    private BcbCdiClient bcbCdiClient;

    @Mock
    private CurrencyExchangeRateRepository fxRepository;

    @Mock
    private CurrencyService currencyService;

    private BenchmarkService benchmarkService;

    @BeforeEach
    void setUp() {
        benchmarkService = new BenchmarkService(analyticsService, bcbCdiClient, fxRepository, currencyService);
    }

    @Test
    void shouldAccumulateCdiAndCompareAgainstPortfolioReturn() {
        YearMonth currentYm = YearMonth.now(ZoneId.of("America/Sao_Paulo"));
        PortfolioEvolutionPointDTO pt = PortfolioEvolutionPointDTO.builder()
                .date(currentYm.atDay(1).toString())
                .returnPercent(new BigDecimal("12.50"))
                .build();

        ArrayList<DailyCdiRate> rates = new ArrayList<>();
        rates.add(new DailyCdiRate(currentYm.atDay(1), new BigDecimal("0.050000")));
        rates.add(new DailyCdiRate(currentYm.atDay(2), new BigDecimal("0.050000")));

        when(analyticsService.getPortfolioEvolution(1L)).thenReturn(List.of(pt));
        when(bcbCdiClient.fetchDailyCdiRates(any(), any())).thenReturn(rates);
        when(fxRepository.findByFromCurrencyAndToCurrencyOrderByTimestampAsc(CurrencyType.USD, CurrencyType.BRL))
                .thenReturn(List.of());
        when(currencyService.getUsdToBrlRate()).thenReturn(new BigDecimal("5.75"));

        PortfolioBenchmarkResponseDTO res = benchmarkService.getBenchmarkComparison(1L, 6);

        assertThat(res.months()).isEqualTo(6);
        assertThat(res.series()).hasSize(6);
        assertThat(res.portfolioTotalReturnPercent()).isEqualByComparingTo("12.50");
        assertThat(res.cdiTotalReturnPercent()).isEqualByComparingTo("0.10");
    }
}
