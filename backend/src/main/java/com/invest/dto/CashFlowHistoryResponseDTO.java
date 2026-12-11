package com.invest.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

public record CashFlowHistoryResponseDTO(
        String referenceCompetence,
        BigDecimal expensesMoMChangePercent,
        BigDecimal investedMoMChangePercent,
        List<CashFlowCategoryShareDTO> categoryDistribution,
        List<CashFlowHistoryPointDTO> months
) implements Serializable {

    public record CashFlowHistoryPointDTO(
            String competence,
            String label,
            BigDecimal totalIncome,
            BigDecimal totalExpenses,
            BigDecimal totalInvested,
            BigDecimal freeBalance
    ) implements Serializable {}
}
