package com.invest.dto;

import com.invest.domain.enums.AssetClass;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.DividendStatus;
import com.invest.domain.enums.DividendType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DividendEntryRequestDTO(
        @NotBlank(message = "ticker é obrigatório")
        @Size(max = 40, message = "ticker deve ter no máximo 40 caracteres")
        String ticker,

        @NotNull(message = "assetClass é obrigatória")
        AssetClass assetClass,

        @NotNull(message = "dividendType é obrigatório")
        DividendType dividendType,

        @NotNull(message = "originalAmount é obrigatório")
        @DecimalMin(value = "0.01", message = "originalAmount deve ser maior que zero")
        BigDecimal originalAmount,

        @NotNull(message = "currency é obrigatória")
        CurrencyType currency,

        @NotNull(message = "paymentDate é obrigatória")
        LocalDate paymentDate,

        DividendStatus status
) {}
