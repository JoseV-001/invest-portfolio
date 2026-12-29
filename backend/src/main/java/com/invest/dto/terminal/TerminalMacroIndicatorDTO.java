package com.invest.dto.terminal;

import java.math.BigDecimal;
import java.time.Instant;

public record TerminalMacroIndicatorDTO(
        String key,
        String label,
        BigDecimal value,
        String unit,
        String referenceDate,
        Instant updatedAt,
        boolean stale,
        String status,
        String errorMessage
) {}
