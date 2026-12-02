package com.invest.provider.crypto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.MarketType;
import com.invest.domain.model.Asset;
import com.invest.provider.QuoteProvider;
import com.invest.provider.QuoteResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

/**
 * Adaptador secundário para cotações cripto 24/7 via API pública Spot da Binance.
 * Cobre pares em BRL (ex.: LINKBRL, SUIBRL) e altcoins em USDT que não existem na AwesomeAPI.
 */
@Component
public class BinanceCryptoAdapter implements QuoteProvider {

    private final RestClient restClient;

    public BinanceCryptoAdapter(
            RestClient.Builder builder,
            @Value("${app.providers.binance.base-url:https://api.binance.com/api/v3/ticker/price}") String baseUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) Duration.ofSeconds(5).toMillis());
        requestFactory.setReadTimeout((int) Duration.ofSeconds(8).toMillis());

        this.restClient = builder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public boolean supports(MarketType market) {
        return market == MarketType.CRYPTO;
    }

    @Override
    public QuoteResult fetchQuote(Asset asset) {
        String norm = asset.getTicker() == null ? "" : asset.getTicker().trim().toUpperCase().replace("/", "-");
        String base = norm.replaceAll("-(USD|BRL|USDT)$", "");
        boolean wantsBrl = asset.getCurrency() == CurrencyType.BRL || norm.endsWith("-BRL");

        if (wantsBrl) {
            QuoteResult brlQuote = tryFetchPair(asset.getTicker(), base + "BRL", CurrencyType.BRL.name());
            if (brlQuote != null) {
                return brlQuote;
            }
        }

        // Fallback em USDT convertido para a moeda do ativo pelo QuoteService quando aplicável
        QuoteResult usdtQuote = tryFetchPair(asset.getTicker(), base + "USDT", CurrencyType.USD.name());
        if (usdtQuote != null) {
            return usdtQuote;
        }

        throw new IllegalStateException("Cotação cripto não encontrada na Binance para " + asset.getTicker());
    }

    private QuoteResult tryFetchPair(String originalTicker, String symbol, String quoteCurrency) {
        try {
            BinancePriceResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder.queryParam("symbol", symbol).build())
                    .retrieve()
                    .body(BinancePriceResponse.class);

            if (response != null && response.price() != null && !response.price().isBlank()) {
                BigDecimal price = new BigDecimal(response.price().trim());
                if (price.compareTo(BigDecimal.ZERO) > 0) {
                    return new QuoteResult(
                            originalTicker,
                            price,
                            quoteCurrency,
                            Instant.now(),
                            "BINANCE_CRYPTO"
                    );
                }
            }
        } catch (Exception ignored) {
            // Permite tentar o próximo par ou próximo provedor no QuoteService
        }
        return null;
    }

    @Override
    public int getPriority() {
        return 2;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BinancePriceResponse(String symbol, String price) {}
}
