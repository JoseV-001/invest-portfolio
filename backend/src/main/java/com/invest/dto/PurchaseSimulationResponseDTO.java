package com.invest.dto;

import com.invest.domain.enums.BudgetAlertLevel;

import java.math.BigDecimal;
import java.util.List;

public record PurchaseSimulationResponseDTO(
        String itemName,
        BigDecimal totalAmount,
        int installments,
        BigDecimal installmentAmount,
        BigDecimal firstInstallmentAmount,
        BigDecimal incomeImpactPercent,
        BigDecimal currentFreeBalance,
        BigDecimal projectedFreeBalance,
        BigDecimal projectedCommitmentPercent,
        BudgetAlertLevel projectedAlertLevel,
        List<MonthlyCommitmentProjection> monthlyProjections,
        int irresponsibilityIndex,
        String verdict,
        String analysis,
        String practicalAdvice,
        boolean aiPowered
) {
    public record MonthlyCommitmentProjection(
            String competence,
            BigDecimal estimatedIncome,
            BigDecimal existingExpenses,
            BigDecimal newInstallment,
            BigDecimal projectedTotalExpenses,
            BigDecimal projectedCommitmentPercent,
            BigDecimal projectedFreeBalance,
            BudgetAlertLevel alertLevel
    ) {}
}
