package com.invest.dto.terminal;

import java.math.BigDecimal;
import java.time.Instant;

public record TerminalAssetRowDTO(
        String ticker,
        String name,
        String assetClass,
        String market,
        String currency,
        boolean benchmark,
        BigDecimal price,
        BigDecimal previousClose,
        BigDecimal changePercent,
        BigDecimal dayHigh,
        BigDecimal dayLow,
        Long volume,
        String quoteDate,
        BigDecimal quantity,
        BigDecimal averagePrice,
        BigDecimal totalValueBrl,
        BigDecimal profitLossBrl,
        BigDecimal profitLossPercent,
        Instant updatedAt,
        boolean stale,
        String status,
        String errorMessage
) {}
