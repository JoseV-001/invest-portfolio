package com.invest.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record PurchaseSimulationRequestDTO(
        @NotBlank(message = "itemName é obrigatório")
        @Size(max = 140, message = "itemName deve ter no máximo 140 caracteres")
        String itemName,

        @NotNull(message = "totalAmount é obrigatório")
        @DecimalMin(value = "0.01", message = "totalAmount deve ser maior que zero")
        BigDecimal totalAmount,

        @NotNull(message = "installments é obrigatório")
        @Min(value = 1, message = "installments deve ser >= 1")
        @Max(value = 60, message = "installments deve ser <= 60")
        Integer installments,

        @NotBlank(message = "reason é obrigatório")
        @Size(max = 400, message = "reason deve ter no máximo 400 caracteres")
        String reason,

        @NotBlank(message = "startCompetence é obrigatória")
        @Pattern(regexp = "^\\d{4}-\\d{2}$", message = "startCompetence deve estar no formato YYYY-MM")
        String startCompetence
) {}
