package com.invest.service;

import com.invest.domain.enums.AssetClass;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.MarketType;
import com.invest.domain.model.Asset;
import com.invest.domain.model.QuoteHistory;
import com.invest.provider.QuoteProvider;
import com.invest.provider.QuoteResult;
import com.invest.repository.AssetRepository;
import com.invest.repository.QuoteHistoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class QuoteService {

    private static final Logger log = LoggerFactory.getLogger(QuoteService.class);

    private final List<QuoteProvider> providers;
    private final AssetRepository assetRepository;
    private final QuoteHistoryRepository quoteHistoryRepository;
    private final ReentrantLock sequentialRefreshLock = new ReentrantLock(true);
    private final ExecutorService quoteExecutor = Executors.newFixedThreadPool(8);

    @Autowired(required = false)
    private CurrencyService currencyService;

    public QuoteService(List<QuoteProvider> providers,
                        AssetRepository assetRepository,
                        QuoteHistoryRepository quoteHistoryRepository) {
        this.providers = providers.stream()
                .sorted(Comparator.comparingInt(QuoteProvider::getPriority))
                .toList();
        this.assetRepository = assetRepository;
        this.quoteHistoryRepository = quoteHistoryRepository;
    }

    @Cacheable(value = "quotes", key = "#asset.ticker", unless = "#result == null || #result.compareTo(T(java.math.BigDecimal).ZERO) <= 0")
    public BigDecimal getLatestPrice(Asset asset) {
        return fetchFromProvidersWithFallback(asset);
    }

    @CachePut(value = "quotes", key = "#asset.ticker", unless = "#result == null || #result.compareTo(T(java.math.BigDecimal).ZERO) <= 0")
    public BigDecimal refreshAndCachePrice(Asset asset) {
        return fetchFromProvidersWithFallback(asset);
    }

    /**
     * Busca cotações de múltiplos ativos em paralelo (até 8 threads) com timeout curto por provedor (3s)
     * e fallback imediato para a última cotação salva no banco.
     */
    public Map<Long, BigDecimal> getLatestPrices(Collection<Asset> assets, boolean refreshQuotes) {
        if (assets == null || assets.isEmpty()) {
            return Map.of();
        }
        Map<Long, CompletableFuture<BigDecimal>> futures = new LinkedHashMap<>();
        for (Asset asset : assets) {
            if (asset == null || asset.getId() == null) {
                continue;
            }
            futures.put(asset.getId(), CompletableFuture.supplyAsync(
                    () -> refreshQuotes ? refreshAndCachePrice(asset) : getLatestPrice(asset),
                    quoteExecutor
            ).completeOnTimeout(null, 3500, TimeUnit.MILLISECONDS));
        }

        Map<Long, BigDecimal> resolved = new HashMap<>(futures.size());
        for (Map.Entry<Long, CompletableFuture<BigDecimal>> entry : futures.entrySet()) {
            Long assetId = entry.getKey();
            try {
                BigDecimal price = entry.getValue().get(4, TimeUnit.SECONDS);
                if (price != null && price.compareTo(BigDecimal.ZERO) > 0) {
                    resolved.put(assetId, price);
                } else {
                    resolved.put(assetId, findLastKnownDbPrice(assetId));
                }
            } catch (Exception ex) {
                resolved.put(assetId, findLastKnownDbPrice(assetId));
            }
        }
        return resolved;
    }

    private BigDecimal findLastKnownDbPrice(Long assetId) {
        if (assetId == null) {
            return BigDecimal.ZERO;
        }
        try {
            return quoteHistoryRepository.findFirstByAssetIdOrderByTimestampDesc(assetId)
                    .map(QuoteHistory::getPrice)
                    .orElse(BigDecimal.ZERO);
        } catch (Exception ex) {
            return BigDecimal.ZERO;
        }
    }

    public Instant getLatestQuoteTimestamp() {
        try {
            return quoteHistoryRepository.findFirstByOrderByTimestampDesc()
                    .map(QuoteHistory::getTimestamp)
                    .orElse(Instant.now());
        } catch (Exception e) {
            return Instant.now();
        }
    }

    private BigDecimal fetchFromProvidersWithFallback(Asset asset) {
        for (QuoteProvider provider : providers) {
            boolean supportsAsset = provider.supports(asset.getMarket())
                    || (asset.getAssetClass() == AssetClass.CRYPTO && provider.supports(MarketType.CRYPTO));
            if (supportsAsset) {
                try {
                    QuoteResult result = CompletableFuture.supplyAsync(() -> provider.fetchQuote(asset), quoteExecutor)
                            .get(3, TimeUnit.SECONDS);
                    if (result != null && result.price() != null && result.price().compareTo(BigDecimal.ZERO) > 0) {
                        BigDecimal adjustedPrice = convertToAssetCurrencyIfNeeded(result.price(), result.currency(), asset.getCurrency());
                        BigDecimal normalizedPrice = adjustedPrice.setScale(FinancialMathEngine.MONEY_SCALE, RoundingMode.HALF_UP);
                        log.info("Cotação para {} obtida via {} -> {} {}",
                                asset.getTicker(), result.providerName(), normalizedPrice, asset.getCurrency());
                        saveQuoteHistorySafely(asset, normalizedPrice, result.providerName());
                        return normalizedPrice;
                    }
                } catch (Exception ex) {
                    log.warn("Falha no provedor {} para {}: {}. Tentando próximo...",
                            provider.getClass().getSimpleName(), asset.getTicker(), ex.getMessage());
                }
            }
        }

        // Se todos os provedores falharem, buscar do último registro em banco de forma isolada
        if (asset.getId() != null) {
            try {
                Optional<QuoteHistory> lastKnown = quoteHistoryRepository.findFirstByAssetIdOrderByTimestampDesc(asset.getId());
                if (lastKnown.isPresent()) {
                    log.warn("Usando última cotação conhecida em banco para {}", asset.getTicker());
                    return lastKnown.get().getPrice();
                }
            } catch (Exception dbEx) {
                log.error("Erro ao consultar histórico local para {}: {}", asset.getTicker(), dbEx.getMessage());
            }
        }

        log.error("Sem cotação disponível para {}", asset.getTicker());
        return BigDecimal.ZERO;
    }

    private BigDecimal convertToAssetCurrencyIfNeeded(BigDecimal price, String sourceCurrency, CurrencyType targetCurrency) {
        if (price == null || sourceCurrency == null || targetCurrency == null || currencyService == null) {
            return price;
        }
        String src = sourceCurrency.trim().toUpperCase();
        if ("USD".equals(src) && targetCurrency == CurrencyType.BRL) {
            BigDecimal usdRate = currencyService.getUsdToBrlRate();
            return FinancialMathEngine.convertUsdToBrl(price, usdRate);
        }
        if ("BRL".equals(src) && targetCurrency == CurrencyType.USD) {
            BigDecimal usdRate = currencyService.getUsdToBrlRate();
            return FinancialMathEngine.convertBrlToUsd(price, usdRate);
        }
        return price;
    }

    private void saveQuoteHistorySafely(Asset asset, BigDecimal price, String source) {
        if (asset.getId() == null) {
            return;
        }
        try {
            QuoteHistory history = QuoteHistory.builder()
                    .asset(asset)
                    .price(price)
                    .currency(asset.getCurrency())
                    .source(source)
                    .timestamp(Instant.now())
                    .build();
            quoteHistoryRepository.save(history);
        } catch (Exception e) {
            log.error("Erro ao salvar histórico de cotação para {}: {}", asset.getTicker(), e.getMessage());
        }
    }

    @Scheduled(cron = "0 0/15 10-18 * * MON-FRI", zone = "America/Sao_Paulo")
    public void scheduledQuotesUpdate() {
        if (!sequentialRefreshLock.tryLock()) {
            log.info("Atualização agendada ignorada pois já existe um refresh sequencial em andamento.");
            return;
        }
        try {
            log.info("Executando atualização agendada sequencial de cotações...");
            List<Asset> activeAssets = assetRepository.findAllByActiveTrue();
            int successCount = 0;
            for (Asset asset : activeAssets) {
                try {
                    BigDecimal updated = refreshAndCachePrice(asset);
                    if (updated != null && updated.compareTo(BigDecimal.ZERO) > 0) {
                        successCount++;
                    }
                } catch (Exception e) {
                    log.error("Erro isolado ao atualizar cotação agendada de {}: {}", asset.getTicker(), e.getMessage());
                }
            }
            log.info("Atualização agendada concluída: {}/{} ativos processados com sucesso.", successCount, activeAssets.size());
        } finally {
            sequentialRefreshLock.unlock();
        }
    }

    @Scheduled(cron = "0 0/30 * * * *", zone = "America/Sao_Paulo")
    public void scheduledCryptoQuotesUpdate() {
        if (!sequentialRefreshLock.tryLock()) {
            return;
        }
        try {
            List<Asset> cryptoAssets = assetRepository.findAllByActiveTrue().stream()
                    .filter(a -> a.getMarket() == MarketType.CRYPTO || a.getAssetClass() == AssetClass.CRYPTO)
                    .toList();
            if (cryptoAssets.isEmpty()) {
                return;
            }
            int successCount = 0;
            for (Asset asset : cryptoAssets) {
                try {
                    BigDecimal updated = refreshAndCachePrice(asset);
                    if (updated != null && updated.compareTo(BigDecimal.ZERO) > 0) {
                        successCount++;
                    }
                } catch (Exception e) {
                    log.error("Erro isolado ao atualizar cotação cripto 24/7 de {}: {}", asset.getTicker(), e.getMessage());
                }
            }
            log.info("Atualização cripto 24/7 concluída: {}/{} ativos processados.", successCount, cryptoAssets.size());
        } finally {
            sequentialRefreshLock.unlock();
        }
    }
}
