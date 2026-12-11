package com.invest.dto;

import com.invest.domain.enums.AssetClass;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.DividendStatus;
import com.invest.domain.enums.DividendType;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record DividendEntryResponseDTO(
        Long id,
        String ticker,
        AssetClass assetClass,
        DividendType dividendType,
        BigDecimal amountBrl,
        BigDecimal originalAmount,
        CurrencyType currency,
        LocalDate paymentDate,
        String competence,
        DividendStatus status,
        Instant createdAt,
        Instant updatedAt
) implements Serializable {}
