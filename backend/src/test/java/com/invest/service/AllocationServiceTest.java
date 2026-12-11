package com.invest.service;

import com.invest.domain.enums.AssetClass;
import com.invest.domain.model.Portfolio;
import com.invest.domain.model.PortfolioAllocation;
import com.invest.dto.PortfolioSummaryDTO;
import com.invest.dto.RebalanceSuggestionDTO;
import com.invest.repository.PortfolioAllocationRepository;
import com.invest.repository.PortfolioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AllocationServiceTest {

    @Mock
    private PortfolioRepository portfolioRepository;

    @Mock
    private PortfolioAllocationRepository allocationRepository;

    @Mock
    private PortfolioService portfolioService;

    private AllocationService allocationService;

    @BeforeEach
    void setUp() {
        allocationService = new AllocationService(portfolioRepository, allocationRepository, portfolioService);
    }

    @Test
    void shouldDistributeContributionWithoutSellingAndMatchExactTotal() {
        Portfolio p = Portfolio.builder().id(1L).name("Principal").build();
        List<PortfolioAllocation> targets = List.of(
                PortfolioAllocation.builder().portfolio(p).assetClass(AssetClass.STOCKS_BR).targetPercentage(new BigDecimal("40.00")).build(),
                PortfolioAllocation.builder().portfolio(p).assetClass(AssetClass.FIIS).targetPercentage(new BigDecimal("30.00")).build(),
                PortfolioAllocation.builder().portfolio(p).assetClass(AssetClass.ETFS_US).targetPercentage(new BigDecimal("30.00")).build()
        );

        Map<AssetClass, BigDecimal> currentPct = new EnumMap<>(AssetClass.class);
        currentPct.put(AssetClass.STOCKS_BR, new BigDecimal("60.00"));
        currentPct.put(AssetClass.FIIS, new BigDecimal("20.00"));
        currentPct.put(AssetClass.ETFS_US, new BigDecimal("20.00"));

        Map<AssetClass, BigDecimal> currentBrl = new EnumMap<>(AssetClass.class);
        currentBrl.put(AssetClass.STOCKS_BR, new BigDecimal("6000.00"));
        currentBrl.put(AssetClass.FIIS, new BigDecimal("2000.00"));
        currentBrl.put(AssetClass.ETFS_US, new BigDecimal("2000.00"));

        PortfolioSummaryDTO summary = PortfolioSummaryDTO.builder()
                .portfolioId(1L)
                .currentUsdBrlRate(new BigDecimal("5.50"))
                .totalGrossEquityBrl(new BigDecimal("10000.00"))
                .allocationByClassPercent(currentPct)
                .allocationByClassBrl(currentBrl)
                .positions(List.of())
                .build();

        when(portfolioService.getPortfolioSummary(1L, false)).thenReturn(summary);
        when(allocationRepository.findByPortfolioIdOrderByAssetClassAsc(1L)).thenReturn(targets);

        RebalanceSuggestionDTO suggestion = allocationService.suggestRebalance(1L, new BigDecimal("1000.01"));

        BigDecimal sumSuggested = suggestion.getItems().stream()
                .map(RebalanceSuggestionDTO.RebalanceItemDTO::getSuggestedAmountBrl)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertThat(sumSuggested).isEqualByComparingTo("1000.01");
        assertThat(suggestion.getItems())
                .filteredOn(i -> i.getAssetClass() == AssetClass.STOCKS_BR)
                .first()
                .extracting(RebalanceSuggestionDTO.RebalanceItemDTO::getSuggestedAmountBrl)
                .isEqualTo(new BigDecimal("0.00"));
    }
}
