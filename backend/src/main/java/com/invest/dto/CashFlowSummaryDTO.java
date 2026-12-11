package com.invest.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

public record CashFlowSummaryDTO(
        String competence,
        BigDecimal totalIncome,
        BigDecimal fixedExpenses,
        BigDecimal subscriptionsTotal,
        BigDecimal variableExpenses,
        BigDecimal totalExpenses,
        BigDecimal totalInvested,
        BigDecimal freeBalance,
        BigDecimal balanceAfterInvestments,
        BigDecimal savingsRatePercent,
        BigDecimal commitmentPercent,
        BudgetAlertDTO budgetAlert,
        List<CashFlowCategoryShareDTO> categoryBreakdown,
        List<CashFlowEntryResponseDTO> entries
) implements Serializable {}
