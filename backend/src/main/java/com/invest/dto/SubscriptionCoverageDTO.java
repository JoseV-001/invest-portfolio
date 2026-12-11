package com.invest.dto;

import java.io.Serializable;
import java.math.BigDecimal;

public record SubscriptionCoverageDTO(
        String competence,
        BigDecimal dividendsMonthBrl,
        BigDecimal averageMonthlyDividendsBrl,
        BigDecimal subscriptionsTotalBrl,
        BigDecimal fixedExpensesTotalBrl,
        BigDecimal coveredAmountBrl,
        BigDecimal remainingToCoverBrl,
        BigDecimal coveragePercent,
        BigDecimal averageCoveragePercent
) implements Serializable {}
