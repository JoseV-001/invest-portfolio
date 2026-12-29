package com.invest.dto.terminal;

import java.time.Instant;

public record TerminalSourceStatusDTO(
        String source,
        String status,
        Instant updatedAt,
        boolean stale,
        String message
) {}
