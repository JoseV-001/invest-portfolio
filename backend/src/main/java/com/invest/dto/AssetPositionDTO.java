package com.invest.dto;

import com.invest.domain.enums.AssetClass;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.MarketType;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
public class AssetPositionDTO {
    private Long assetId;
    private String ticker;
    private String name;
    private AssetClass assetClass;
    private MarketType market;
    private CurrencyType currency;
    private BigDecimal quantity;
    private BigDecimal averagePrice;
    private BigDecimal currentPrice;
    private BigDecimal totalInvested;
    private BigDecimal currentGrossValue;
    private BigDecimal totalInvestedBrl;
    private BigDecimal currentGrossValueBrl;
    private BigDecimal profitLossBrl;
    private BigDecimal returnRatePercent;
    private BigDecimal portfolioSharePercent;

    // Campos informativos para Renda Fixa (CDB pos-fixado CDI)
    private boolean fixedIncome;
    private String issuer;
    private BigDecimal cdiPercentage;
    private LocalDate purchaseDate;
    private BigDecimal netValueBrl;
    private BigDecimal iofAmountBrl;
    private BigDecimal irAmountBrl;
    private BigDecimal irRatePercent;
}
