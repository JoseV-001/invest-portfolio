package com.invest.provider.crypto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.invest.domain.enums.AssetClass;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.MarketType;
import com.invest.domain.model.Asset;
import com.invest.provider.QuoteProvider;
import com.invest.provider.QuoteResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

@Component
public class AwesomeApiCryptoAdapter implements QuoteProvider {

    private static final ParameterizedTypeReference<Map<String, CryptoQuoteDetail>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    public AwesomeApiCryptoAdapter(
            RestClient.Builder builder,
            @Value("${app.providers.awesomeapi.base-url:https://economia.awesomeapi.com.br/last}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    @Override
    public boolean supports(MarketType market) {
        return market == MarketType.CRYPTO;
    }

    @Override
    public QuoteResult fetchQuote(Asset asset) {
        String pair = resolveCryptoPair(asset);
        String key = pair.replace("-", "");

        Map<String, CryptoQuoteDetail> response = restClient.get()
                .uri("/{pair}", pair)
                .retrieve()
                .body(RESPONSE_TYPE);

        if (response != null && response.containsKey(key)) {
            CryptoQuoteDetail detail = response.get(key);
            if (detail != null && detail.bid() != null && !detail.bid().isBlank()) {
                BigDecimal price = new BigDecimal(detail.bid());
                if (price.compareTo(BigDecimal.ZERO) > 0) {
                    String quoteCurrency = pair.endsWith("-BRL") ? CurrencyType.BRL.name() : CurrencyType.USD.name();
                    return new QuoteResult(
                            asset.getTicker(),
                            price,
                            quoteCurrency,
                            Instant.now(),
                            "AWESOMEAPI_CRYPTO"
                    );
                }
            }
        }
        throw new IllegalStateException("Cotação cripto não encontrada via AwesomeAPI para " + pair);
    }

    @Override
    public int getPriority() {
        return 1;
    }

    public static String resolveCryptoPair(Asset asset) {
        String norm = asset.getTicker() == null ? "" : asset.getTicker().trim().toUpperCase().replace("/", "-");
        String base = norm.replaceAll("-(USD|BRL)$", "");
        if (base.contains("-")) {
            return base;
        }
        String quoteSuffix = asset.getCurrency() == CurrencyType.BRL ? "-BRL" : "-USD";
        return base + quoteSuffix;
    }

    public static boolean isCryptoAsset(Asset asset) {
        return asset != null
                && (asset.getMarket() == MarketType.CRYPTO || asset.getAssetClass() == AssetClass.CRYPTO);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CryptoQuoteDetail(String bid, String ask, String high, String low) {}
}
