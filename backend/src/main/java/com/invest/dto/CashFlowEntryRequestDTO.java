package com.invest.dto;

import com.invest.domain.enums.CashFlowEntryStatus;
import com.invest.domain.enums.CashFlowEntryType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CashFlowEntryRequestDTO(
        @NotBlank(message = "competence é obrigatória")
        @Pattern(regexp = "^\\d{4}-\\d{2}$", message = "competence deve estar no formato YYYY-MM")
        String competence,

        @NotBlank(message = "description é obrigatória")
        @Size(max = 160, message = "description deve ter no máximo 160 caracteres")
        String description,

        @NotBlank(message = "category é obrigatória")
        @Size(max = 60, message = "category deve ter no máximo 60 caracteres")
        String category,

        @NotNull(message = "entryType é obrigatório")
        CashFlowEntryType entryType,

        @NotNull(message = "amount é obrigatório")
        @DecimalMin(value = "0.01", message = "amount deve ser maior que zero")
        BigDecimal amount,

        @NotNull(message = "entryDate é obrigatória")
        LocalDate entryDate,

        @Min(value = 1, message = "dueDay deve ser entre 1 e 31")
        @Max(value = 31, message = "dueDay deve ser entre 1 e 31")
        Integer dueDay,

        CashFlowEntryStatus status,

        Boolean recurring,

        Boolean activeRecurrence,

        String installmentGroupId,

        @Min(value = 1, message = "installmentNumber deve ser >= 1")
        Integer installmentNumber,

        @Min(value = 1, message = "totalInstallments deve ser >= 1")
        Integer totalInstallments
) {}
