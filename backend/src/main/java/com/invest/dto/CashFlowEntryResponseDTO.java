package com.invest.dto;

import com.invest.domain.enums.CashFlowEntryStatus;
import com.invest.domain.enums.CashFlowEntryType;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record CashFlowEntryResponseDTO(
        Long id,
        String competence,
        String description,
        String category,
        CashFlowEntryType entryType,
        BigDecimal amount,
        LocalDate entryDate,
        Integer dueDay,
        CashFlowEntryStatus status,
        boolean recurring,
        boolean activeRecurrence,
        String installmentGroupId,
        Integer installmentNumber,
        Integer totalInstallments,
        Instant createdAt,
        Instant updatedAt
) implements Serializable {}
