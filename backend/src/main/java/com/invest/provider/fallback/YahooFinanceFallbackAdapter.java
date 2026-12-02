package com.invest.provider.fallback;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.invest.domain.enums.AssetClass;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.MarketType;
import com.invest.domain.model.Asset;
import com.invest.provider.QuoteProvider;
import com.invest.provider.QuoteResult;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Component
public class YahooFinanceFallbackAdapter implements QuoteProvider {

    private static final Map<String, String> YAHOO_CRYPTO_ALIASES = Map.of(
            "SUI", "SUI20947"
    );

    private final RestClient restClient;

    public YahooFinanceFallbackAdapter(RestClient.Builder builder) {
        this.restClient = builder
                .baseUrl("https://query1.finance.yahoo.com/v8/finance/chart")
                .defaultHeader("User-Agent", "Mozilla/5.0")
                .build();
    }

    @Override
    public boolean supports(MarketType market) {
        return true; // Fallback universal para B3, US e Criptoativos
    }

    @Override
    public QuoteResult fetchQuote(Asset asset) {
        String queryTicker = resolveYahooTicker(asset);
        QuoteResult direct = fetchSingleTicker(asset, queryTicker);
        if (direct != null) {
            return direct;
        }

        boolean isCrypto = asset.getMarket() == MarketType.CRYPTO || asset.getAssetClass() == AssetClass.CRYPTO;
        if (isCrypto && queryTicker.endsWith("-BRL")) {
            String usdTicker = queryTicker.substring(0, queryTicker.length() - 4) + "-USD";
            QuoteResult usdFallback = fetchSingleTicker(asset, usdTicker);
            if (usdFallback != null) {
                return usdFallback;
            }
        }
        throw new IllegalStateException("Falha no fallback Yahoo Finance para " + asset.getTicker() + " (" + queryTicker + ")");
    }

    private QuoteResult fetchSingleTicker(Asset asset, String queryTicker) {
        try {
            YahooChartResponse response = restClient.get()
                    .uri("/{ticker}?interval=1d&range=1d", queryTicker)
                    .retrieve()
                    .body(YahooChartResponse.class);

            if (response != null && response.chart() != null && response.chart().result() != null && !response.chart().result().isEmpty()) {
                var meta = response.chart().result().get(0).meta();
                if (meta != null && meta.regularMarketPrice() != null && meta.regularMarketPrice().compareTo(BigDecimal.ZERO) > 0) {
                    String returnedCurrency = (meta.currency() != null && !meta.currency().isBlank())
                            ? meta.currency().toUpperCase()
                            : asset.getCurrency().name();
                    return new QuoteResult(
                            asset.getTicker(),
                            meta.regularMarketPrice(),
                            returnedCurrency,
                            Instant.now(),
                            "YAHOO_FALLBACK"
                    );
                }
            }
        } catch (Exception ignored) {
            // Retorna null para permitir fallback adicional ou próximo provedor
        }
        return null;
    }

    public static String resolveYahooTicker(Asset asset) {
        String norm = asset.getTicker() == null ? "" : asset.getTicker().trim().toUpperCase();
        if (asset.getMarket() == MarketType.B3) {
            return norm.endsWith(".SA") ? norm : norm + ".SA";
        }
        if (asset.getMarket() == MarketType.CRYPTO || asset.getAssetClass() == AssetClass.CRYPTO) {
            String base = norm.replace("/", "-").replaceAll("-(USD|BRL)$", "");
            if (base.contains("-")) {
                return base;
            }
            String yahooBase = YAHOO_CRYPTO_ALIASES.getOrDefault(base, base);
            return asset.getCurrency() == CurrencyType.BRL
                    ? yahooBase + "-BRL"
                    : yahooBase + "-USD";
        }
        return norm;
    }

    @Override
    public int getPriority() {
        return 99; // Menor prioridade (fallback)
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record YahooChartResponse(Chart chart) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Chart(List<Result> result) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Result(Meta meta) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Meta(BigDecimal regularMarketPrice, String currency) {}
}
