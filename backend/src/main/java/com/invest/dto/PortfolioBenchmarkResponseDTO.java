package com.invest.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

public record PortfolioBenchmarkResponseDTO(
        int months,
        BigDecimal portfolioTotalReturnPercent,
        BigDecimal cdiTotalReturnPercent,
        BigDecimal usdBrlTotalChangePercent,
        List<BenchmarkPointDTO> series
) implements Serializable {

    public record BenchmarkPointDTO(
            String competence,
            String label,
            BigDecimal portfolioReturnPercent,
            BigDecimal cdiAccumulatedPercent,
            BigDecimal usdBrlChangePercent
    ) implements Serializable {}
}
