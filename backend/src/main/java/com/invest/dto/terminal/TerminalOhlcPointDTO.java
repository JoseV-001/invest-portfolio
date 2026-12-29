package com.invest.dto.terminal;

import java.math.BigDecimal;

public record TerminalOhlcPointDTO(
        String date,
        BigDecimal open,
        BigDecimal high,
        BigDecimal low,
        BigDecimal close,
        Long volume
) {}
