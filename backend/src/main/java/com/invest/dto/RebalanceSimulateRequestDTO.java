package com.invest.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record RebalanceSimulateRequestDTO(
        @NotNull(message = "contributionAmount é obrigatório")
        @DecimalMin(value = "0.01", message = "contributionAmount deve ser maior que zero")
        BigDecimal contributionAmount
) {}
