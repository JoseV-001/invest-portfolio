package com.invest.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

public record DividendsOverviewDTO(
        String competence,
        BigDecimal receivedMonthBrl,
        BigDecimal provisionedMonthBrl,
        BigDecimal last12MonthsBrl,
        BigDecimal monthlyAverageBrl,
        BigDecimal yieldOnCostPercent,
        SubscriptionCoverageDTO subscriptionCoverage,
        List<DividendEntryResponseDTO> entries
) implements Serializable {}
