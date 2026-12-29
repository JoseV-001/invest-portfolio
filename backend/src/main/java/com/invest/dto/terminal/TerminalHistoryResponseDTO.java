package com.invest.dto.terminal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record TerminalHistoryResponseDTO(
        String ticker,
        String range,
        String currency,
        List<TerminalOhlcPointDTO> points,
        BigDecimal periodHigh,
        BigDecimal periodLow,
        BigDecimal periodChangePercent,
        Instant updatedAt,
        boolean stale,
        String status,
        String source,
        String errorMessage
) {}
