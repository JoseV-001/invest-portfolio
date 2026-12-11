package com.invest.dto;

import com.invest.domain.enums.BudgetAlertLevel;

import java.io.Serializable;
import java.math.BigDecimal;

public record BudgetAlertDTO(
        BudgetAlertLevel level,
        String message,
        BigDecimal commitmentPercent
) implements Serializable {}
