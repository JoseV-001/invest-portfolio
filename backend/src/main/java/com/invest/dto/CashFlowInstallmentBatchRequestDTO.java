package com.invest.dto;

import com.invest.domain.enums.CashFlowEntryStatus;
import com.invest.domain.enums.InstallmentInterestMode;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record CashFlowInstallmentBatchRequestDTO(
        @NotBlank(message = "description é obrigatória")
        @Size(max = 140, message = "description deve ter no máximo 140 caracteres")
        String description,

        @NotBlank(message = "category é obrigatória")
        @Size(max = 60, message = "category deve ter no máximo 60 caracteres")
        String category,

        @NotNull(message = "totalAmount é obrigatório")
        @DecimalMin(value = "0.01", message = "totalAmount deve ser maior que zero")
        BigDecimal totalAmount,

        @NotNull(message = "installments é obrigatório")
        @Min(value = 1, message = "installments deve ser >= 1")
        @Max(value = 60, message = "installments deve ser <= 60")
        Integer installments,

        @NotBlank(message = "startCompetence é obrigatória")
        @Pattern(regexp = "^\\d{4}-\\d{2}$", message = "startCompetence deve estar no formato YYYY-MM")
        String startCompetence,

        @Min(value = 1, message = "dueDay deve ser entre 1 e 31")
        @Max(value = 31, message = "dueDay deve ser entre 1 e 31")
        Integer dueDay,

        CashFlowEntryStatus status,

        InstallmentInterestMode interestMode,

        @DecimalMin(value = "0", message = "interestRate deve ser >= 0")
        @DecimalMax(value = "1000", message = "interestRate deve ser <= 1000")
        BigDecimal interestRate
) {}
