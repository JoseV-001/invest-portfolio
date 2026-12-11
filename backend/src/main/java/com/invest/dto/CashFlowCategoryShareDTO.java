package com.invest.dto;

import java.io.Serializable;
import java.math.BigDecimal;

public record CashFlowCategoryShareDTO(
        String category,
        BigDecimal totalAmount,
        BigDecimal sharePercent
) implements Serializable {}
