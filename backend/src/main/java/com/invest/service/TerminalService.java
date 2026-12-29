package com.invest.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.invest.domain.enums.AssetClass;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.MarketType;
import com.invest.domain.model.Asset;
import com.invest.dto.AssetPositionDTO;
import com.invest.dto.PortfolioSummaryDTO;
import com.invest.dto.terminal.TerminalAssetRowDTO;
import com.invest.dto.terminal.TerminalHistoryResponseDTO;
import com.invest.dto.terminal.TerminalMacroDTO;
import com.invest.dto.terminal.TerminalMacroIndicatorDTO;
import com.invest.dto.terminal.TerminalOhlcPointDTO;
import com.invest.dto.terminal.TerminalSnapshotResponseDTO;
import com.invest.dto.terminal.TerminalSourceStatusDTO;
import com.invest.provider.bcb.BcbMacroClient;
import com.invest.provider.fallback.YahooFinanceFallbackAdapter;
import com.invest.security.CurrentUserProvider;
import com.invest.service.TerminalCacheStore.CachedEntry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

@Service
public class TerminalService {

    private static final Logger log = LoggerFactory.getLogger(TerminalService.class);
    private static final ZoneId BRT = ZoneId.of("America/Sao_Paulo");
    private static final Duration SNAPSHOT_SOFT_TTL = Duration.ofMinutes(3);
    private static final Duration HISTORY_SOFT_TTL = Duration.ofMinutes(5);
    private static final Pattern TICKER_PATTERN = Pattern.compile("^[A-Za-z0-9.^_-]{1,24}$");
    private static final Set<String> VALID_RANGES = Set.of("1mo", "3mo", "6mo", "1y");
    private static final String BENCHMARK_TICKER = "^BVSP";

    private final CurrentUserProvider currentUserProvider;
    private final PortfolioService portfolioService;
    private final BcbMacroClient bcbMacroClient;
    private final TerminalCacheStore cacheStore;
    private final RestClient yahooClient;
    private final ExecutorService executor = Executors.newFixedThreadPool(6, r -> {
        Thread t = new Thread(r);
        t.setName("terminal-yahoo-" + t.getId());
        t.setDaemon(true);
        return t;
    });

    @Autowired
    public TerminalService(
            CurrentUserProvider currentUserProvider,
            PortfolioService portfolioService,
            BcbMacroClient bcbMacroClient,
            TerminalCacheStore cacheStore,
            RestClient.Builder builder,
            @Value("${app.providers.yahoo.base-url:https://query1.finance.yahoo.com/v8/finance/chart}") String yahooBaseUrl) {
        this(currentUserProvider, portfolioService, bcbMacroClient, cacheStore, builder, yahooBaseUrl, true);
    }

    TerminalService(
            CurrentUserProvider currentUserProvider,
            PortfolioService portfolioService,
            BcbMacroClient bcbMacroClient,
            TerminalCacheStore cacheStore,
            RestClient.Builder builder,
            String yahooBaseUrl,
            boolean configureTimeouts) {
        this.currentUserProvider = currentUserProvider;
        this.portfolioService = portfolioService;
        this.bcbMacroClient = bcbMacroClient;
        this.cacheStore = cacheStore;

        RestClient.Builder yb = builder.clone()
                .baseUrl(yahooBaseUrl)
                .defaultHeader("User-Agent", "Mozilla/5.0");
        if (configureTimeouts) {
            SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
            rf.setConnectTimeout((int) Duration.ofSeconds(3).toMillis());
            rf.setReadTimeout((int) Duration.ofSeconds(6).toMillis());
            yb.requestFactory(rf);
        }
        this.yahooClient = yb.build();
    }

    public TerminalSnapshotResponseDTO getSnapshot(boolean force) {
        Long userId = currentUserProvider.getCurrentUserId();
        TerminalMacroDTO macro = bcbMacroClient.getMacro(force);

        List<AssetPositionDTO> positions = List.of();
        try {
            PortfolioSummaryDTO summary = portfolioService.getPortfolioSummaryForUser(userId, null, false);
            if (summary != null && summary.getPositions() != null) {
                positions = summary.getPositions();
            }
        } catch (IllegalArgumentException ex) {
            // Usuário ainda sem carteira cadastrada: exibe ao menos o benchmark ^BVSP e macro BCB
            log.debug("Usuário {} ainda sem carteira ao abrir Modo Terminal: {}", userId, ex.getMessage());
        }

        List<CompletableFuture<TerminalAssetRowDTO>> futures = new ArrayList<>();

        // Benchmark fixo: Ibovespa (^BVSP)
        futures.add(CompletableFuture.supplyAsync(() -> fetchBenchmarkRow(force), executor));

        for (AssetPositionDTO pos : positions) {
            if (pos.isFixedIncome() || pos.getAssetClass() == AssetClass.CASH) {
                futures.add(CompletableFuture.completedFuture(buildFixedIncomeRow(pos)));
            } else {
                futures.add(CompletableFuture.supplyAsync(() -> fetchMarketAssetRow(pos, force), executor));
            }
        }

        List<TerminalAssetRowDTO> assets = futures.stream()
                .map(CompletableFuture::join)
                .toList();

        List<TerminalSourceStatusDTO> sources = buildSourcesStatus(macro, assets);
        return new TerminalSnapshotResponseDTO(macro, assets, sources, Instant.now());
    }

    public TerminalHistoryResponseDTO getHistory(String rawTicker, String rawRange, boolean force) {
        String ticker = rawTicker == null ? "" : rawTicker.trim().toUpperCase();
        if (!TICKER_PATTERN.matcher(ticker).matches()) {
            throw new IllegalArgumentException("Ticker inválido para consulta histórica: " + rawTicker);
        }

        String range = (rawRange == null || rawRange.isBlank()) ? "3mo" : rawRange.trim().toLowerCase();
        if (!VALID_RANGES.contains(range)) {
            throw new IllegalArgumentException("Range inválido. Use: 1mo, 3mo, 6mo ou 1y.");
        }

        String yahooTicker = resolveYahooTickerForHistory(ticker);
        String cacheKey = "history:" + yahooTicker + ":" + range;
        Optional<CachedEntry<TerminalHistoryResponseDTO>> cachedOpt =
                cacheStore.get(cacheKey, TerminalHistoryResponseDTO.class);

        boolean shouldFetch = cachedOpt.isEmpty()
                || !cacheStore.isFresh(cachedOpt.get(), HISTORY_SOFT_TTL)
                || (force && cacheStore.canForceRefresh(cachedOpt.get(), TerminalCacheStore.FORCE_REFRESH_COOLDOWN));

        if (!shouldFetch) {
            TerminalHistoryResponseDTO c = cachedOpt.get().payload();
            return new TerminalHistoryResponseDTO(
                    ticker, range, c.currency(), c.points(),
                    c.periodHigh(), c.periodLow(), c.periodChangePercent(),
                    cachedOpt.get().updatedAt(), false, "OK", "YAHOO_FINANCE", null
            );
        }

        try {
            TerminalHistoryResponseDTO fresh = fetchYahooHistoryWithCryptoFallback(ticker, yahooTicker, range);
            CachedEntry<TerminalHistoryResponseDTO> saved = cacheStore.put(cacheKey, fresh, force);
            return new TerminalHistoryResponseDTO(
                    fresh.ticker(), fresh.range(), fresh.currency(), fresh.points(),
                    fresh.periodHigh(), fresh.periodLow(), fresh.periodChangePercent(),
                    saved.updatedAt(), false, "OK", "YAHOO_FINANCE", null
            );
        } catch (Exception ex) {
            String reason = summarizeError(ex);
            log.warn("Falha ao buscar histórico Yahoo para {} ({}, {}): {}", ticker, yahooTicker, range, reason);
            if (cachedOpt.isPresent()) {
                TerminalHistoryResponseDTO old = cachedOpt.get().payload();
                return new TerminalHistoryResponseDTO(
                        ticker, range, old.currency(), old.points(),
                        old.periodHigh(), old.periodLow(), old.periodChangePercent(),
                        cachedOpt.get().updatedAt(), true, "STALE", "YAHOO_FINANCE", reason
                );
            }
            return new TerminalHistoryResponseDTO(
                    ticker, range, null, List.of(),
                    null, null, null,
                    null, false, "ERROR", "YAHOO_FINANCE", reason
            );
        }
    }

    private TerminalAssetRowDTO fetchBenchmarkRow(boolean force) {
        YahooQuoteSnapshot snap = loadYahooQuote(BENCHMARK_TICKER, force);
        if (snap.status().equals("ERROR")) {
            return new TerminalAssetRowDTO(
                    BENCHMARK_TICKER, "Ibovespa", "INDEX", "B3", "BRL", true,
                    null, null, null, null, null, null, null,
                    null, null, null, null, null,
                    null, false, "ERROR", snap.errorMessage()
            );
        }
        return new TerminalAssetRowDTO(
                BENCHMARK_TICKER, "Ibovespa", "INDEX", "B3", snap.currency() != null ? snap.currency() : "BRL", true,
                snap.price(), snap.previousClose(), snap.changePercent(),
                snap.dayHigh(), snap.dayLow(), snap.volume(), snap.quoteDate(),
                null, null, null, null, null,
                snap.updatedAt(), snap.stale(), snap.status(), snap.errorMessage()
        );
    }

    private TerminalAssetRowDTO buildFixedIncomeRow(AssetPositionDTO pos) {
        BigDecimal grossValue = pos.getCurrentGrossValueBrl();
        return new TerminalAssetRowDTO(
                pos.getTicker(),
                pos.getIssuer() != null && !pos.getIssuer().isBlank() ? pos.getIssuer() : pos.getName(),
                pos.getAssetClass() != null ? pos.getAssetClass().name() : "FIXED_INCOME",
                pos.getMarket() != null ? pos.getMarket().name() : "B3",
                pos.getCurrency() != null ? pos.getCurrency().name() : "BRL",
                false,
                grossValue,
                pos.getTotalInvestedBrl(),
                pos.getReturnRatePercent(),
                null,
                null,
                null,
                LocalDate.now(BRT).toString(),
                pos.getQuantity(),
                pos.getAveragePrice(),
                grossValue,
                pos.getProfitLossBrl(),
                pos.getReturnRatePercent(),
                Instant.now(),
                false,
                "OK",
                null
        );
    }

    private TerminalAssetRowDTO fetchMarketAssetRow(AssetPositionDTO pos, boolean force) {
        String yahooTicker = resolveYahooTickerFromPosition(pos);
        YahooQuoteSnapshot snap = loadYahooQuote(yahooTicker, force);
        if ("ERROR".equals(snap.status())) {
            // Nunca inventa preço; sinaliza o erro apenas nesta linha e preserva dados reais da posição
            return new TerminalAssetRowDTO(
                    pos.getTicker(),
                    pos.getName(),
                    pos.getAssetClass() != null ? pos.getAssetClass().name() : null,
                    pos.getMarket() != null ? pos.getMarket().name() : null,
                    pos.getCurrency() != null ? pos.getCurrency().name() : null,
                    false,
                    null, null, null, null, null, null, null,
                    pos.getQuantity(),
                    pos.getAveragePrice(),
                    pos.getCurrentGrossValueBrl(),
                    pos.getProfitLossBrl(),
                    pos.getReturnRatePercent(),
                    null,
                    false,
                    "ERROR",
                    snap.errorMessage()
            );
        }

        return new TerminalAssetRowDTO(
                pos.getTicker(),
                pos.getName(),
                pos.getAssetClass() != null ? pos.getAssetClass().name() : null,
                pos.getMarket() != null ? pos.getMarket().name() : null,
                snap.currency() != null ? snap.currency() : (pos.getCurrency() != null ? pos.getCurrency().name() : null),
                false,
                snap.price(),
                snap.previousClose(),
                snap.changePercent(),
                snap.dayHigh(),
                snap.dayLow(),
                snap.volume(),
                snap.quoteDate(),
                pos.getQuantity(),
                pos.getAveragePrice(),
                pos.getCurrentGrossValueBrl(),
                pos.getProfitLossBrl(),
                pos.getReturnRatePercent(),
                snap.updatedAt(),
                snap.stale(),
                snap.status(),
                snap.errorMessage()
        );
    }

    private YahooQuoteSnapshot loadYahooQuote(String yahooTicker, boolean force) {
        String cacheKey = "quote:" + yahooTicker;
        Optional<CachedEntry<YahooQuoteSnapshot>> cachedOpt =
                cacheStore.get(cacheKey, YahooQuoteSnapshot.class);

        boolean shouldFetch = cachedOpt.isEmpty()
                || !cacheStore.isFresh(cachedOpt.get(), SNAPSHOT_SOFT_TTL)
                || (force && cacheStore.canForceRefresh(cachedOpt.get(), TerminalCacheStore.FORCE_REFRESH_COOLDOWN));

        if (!shouldFetch) {
            YahooQuoteSnapshot c = cachedOpt.get().payload();
            return new YahooQuoteSnapshot(
                    c.price(), c.previousClose(), c.changePercent(),
                    c.dayHigh(), c.dayLow(), c.volume(), c.quoteDate(),
                    c.currency(), cachedOpt.get().updatedAt(), false, "OK", null
            );
        }

        try {
            YahooQuoteSnapshot fresh = fetchYahooQuoteWithCryptoFallback(yahooTicker);
            CachedEntry<YahooQuoteSnapshot> saved = cacheStore.put(cacheKey, fresh, force);
            return new YahooQuoteSnapshot(
                    fresh.price(), fresh.previousClose(), fresh.changePercent(),
                    fresh.dayHigh(), fresh.dayLow(), fresh.volume(), fresh.quoteDate(),
                    fresh.currency(), saved.updatedAt(), false, "OK", null
            );
        } catch (Exception ex) {
            String reason = summarizeError(ex);
            log.warn("Falha ao consultar Yahoo Finance para {}: {}", yahooTicker, reason);
            if (cachedOpt.isPresent()) {
                YahooQuoteSnapshot old = cachedOpt.get().payload();
                return new YahooQuoteSnapshot(
                        old.price(), old.previousClose(), old.changePercent(),
                        old.dayHigh(), old.dayLow(), old.volume(), old.quoteDate(),
                        old.currency(), cachedOpt.get().updatedAt(), true, "STALE", reason
                );
            }
            return new YahooQuoteSnapshot(
                    null, null, null, null, null, null, null, null,
                    null, false, "ERROR", "Ticker indisponível ou deslistado (" + reason + ")"
            );
        }
    }

    private YahooQuoteSnapshot fetchYahooQuoteWithCryptoFallback(String yahooTicker) {
        try {
            return fetchYahooQuote(yahooTicker);
        } catch (Exception primaryErr) {
            if (yahooTicker.endsWith("-BRL")) {
                String base = yahooTicker.substring(0, yahooTicker.length() - 4);
                String usdTicker = "SUI".equals(base) ? "SUI20947-USD" : base + "-USD";
                return fetchYahooQuote(usdTicker);
            }
            throw primaryErr;
        }
    }

    private TerminalHistoryResponseDTO fetchYahooHistoryWithCryptoFallback(String displayTicker, String yahooTicker, String range) {
        try {
            return fetchYahooHistory(displayTicker, yahooTicker, range);
        } catch (Exception primaryErr) {
            if (yahooTicker.endsWith("-BRL")) {
                String base = yahooTicker.substring(0, yahooTicker.length() - 4);
                String usdTicker = "SUI".equals(base) ? "SUI20947-USD" : base + "-USD";
                return fetchYahooHistory(displayTicker, usdTicker, range);
            }
            throw primaryErr;
        }
    }

    private YahooQuoteSnapshot fetchYahooQuote(String yahooTicker) {
        YahooChartResponse response = yahooClient.get()
                .uri("/{ticker}?range=5d&interval=1d", yahooTicker)
                .retrieve()
                .body(YahooChartResponse.class);

        if (response == null || response.chart() == null || response.chart().result() == null || response.chart().result().isEmpty()) {
            throw new IllegalStateException("Sem dados no Yahoo Finance para " + yahooTicker);
        }
        YahooResult res = response.chart().result().get(0);
        YahooMeta meta = res.meta();
        if (meta == null || meta.regularMarketPrice() == null || meta.regularMarketPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("Preço ausente no Yahoo Finance para " + yahooTicker);
        }

        BigDecimal price = meta.regularMarketPrice().setScale(4, RoundingMode.HALF_UP);
        BigDecimal prevClose = meta.chartPreviousClose() != null
                ? meta.chartPreviousClose().setScale(4, RoundingMode.HALF_UP)
                : (meta.previousClose() != null ? meta.previousClose().setScale(4, RoundingMode.HALF_UP) : null);

        // Quando range=5d, tenta usar o fechamento do penúltimo pregão como previousClose diário real
        if (res.indicators() != null && res.indicators().quote() != null && !res.indicators().quote().isEmpty()) {
            List<BigDecimal> closes = res.indicators().quote().get(0).close();
            if (closes != null) {
                List<BigDecimal> validCloses = closes.stream().filter(v -> v != null && v.compareTo(BigDecimal.ZERO) > 0).toList();
                if (validCloses.size() >= 2) {
                    prevClose = validCloses.get(validCloses.size() - 2).setScale(4, RoundingMode.HALF_UP);
                }
            }
        }

        BigDecimal changePercent = null;
        if (prevClose != null && prevClose.compareTo(BigDecimal.ZERO) > 0) {
            changePercent = price.subtract(prevClose)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(prevClose, 2, RoundingMode.HALF_UP);
        }

        String quoteDate = meta.regularMarketTime() != null
                ? Instant.ofEpochSecond(meta.regularMarketTime()).atZone(BRT).toLocalDate().toString()
                : null;

        return new YahooQuoteSnapshot(
                price,
                prevClose,
                changePercent,
                meta.regularMarketDayHigh() != null ? meta.regularMarketDayHigh().setScale(4, RoundingMode.HALF_UP) : null,
                meta.regularMarketDayLow() != null ? meta.regularMarketDayLow().setScale(4, RoundingMode.HALF_UP) : null,
                meta.regularMarketVolume(),
                quoteDate,
                meta.currency() != null ? meta.currency().toUpperCase() : null,
                Instant.now(),
                false,
                "OK",
                null
        );
    }

    private TerminalHistoryResponseDTO fetchYahooHistory(String displayTicker, String yahooTicker, String range) {
        YahooChartResponse response = yahooClient.get()
                .uri("/{ticker}?range={range}&interval=1d", yahooTicker, range)
                .retrieve()
                .body(YahooChartResponse.class);

        if (response == null || response.chart() == null || response.chart().result() == null || response.chart().result().isEmpty()) {
            throw new IllegalStateException("Histórico indisponível no Yahoo Finance para " + yahooTicker);
        }
        YahooResult res = response.chart().result().get(0);
        List<Long> timestamps = res.timestamp();
        YahooQuoteSeries series = (res.indicators() != null && res.indicators().quote() != null && !res.indicators().quote().isEmpty())
                ? res.indicators().quote().get(0)
                : null;

        if (timestamps == null || series == null || series.close() == null || timestamps.isEmpty()) {
            throw new IllegalStateException("Série histórica vazia para " + yahooTicker);
        }

        List<TerminalOhlcPointDTO> points = new ArrayList<>();
        BigDecimal periodHigh = null;
        BigDecimal periodLow = null;

        for (int i = 0; i < timestamps.size(); i++) {
            BigDecimal close = safeGet(series.close(), i);
            if (close == null || close.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal open = safeGet(series.open(), i);
            BigDecimal high = safeGet(series.high(), i);
            BigDecimal low = safeGet(series.low(), i);
            Long vol = safeGetLong(series.volume(), i);

            BigDecimal c = close.setScale(4, RoundingMode.HALF_UP);
            BigDecimal o = open != null ? open.setScale(4, RoundingMode.HALF_UP) : c;
            BigDecimal h = high != null ? high.setScale(4, RoundingMode.HALF_UP) : c;
            BigDecimal l = low != null ? low.setScale(4, RoundingMode.HALF_UP) : c;

            if (h.compareTo(BigDecimal.ZERO) > 0 && (periodHigh == null || h.compareTo(periodHigh) > 0)) periodHigh = h;
            if (l.compareTo(BigDecimal.ZERO) > 0 && (periodLow == null || l.compareTo(periodLow) < 0)) periodLow = l;

            String date = Instant.ofEpochSecond(timestamps.get(i)).atZone(BRT).toLocalDate().toString();
            points.add(new TerminalOhlcPointDTO(date, o, h, l, c, vol));
        }

        if (points.isEmpty()) {
            throw new IllegalStateException("Nenhum ponto válido retornado para " + yahooTicker);
        }

        BigDecimal firstClose = points.get(0).close();
        BigDecimal lastClose = points.get(points.size() - 1).close();
        BigDecimal periodChangePercent = firstClose.compareTo(BigDecimal.ZERO) > 0
                ? lastClose.subtract(firstClose).multiply(BigDecimal.valueOf(100)).divide(firstClose, 2, RoundingMode.HALF_UP)
                : null;

        String currency = (res.meta() != null && res.meta().currency() != null)
                ? res.meta().currency().toUpperCase()
                : null;

        return new TerminalHistoryResponseDTO(
                displayTicker, range, currency, points,
                periodHigh, periodLow, periodChangePercent,
                Instant.now(), false, "OK", "YAHOO_FINANCE", null
        );
    }

    private List<TerminalSourceStatusDTO> buildSourcesStatus(TerminalMacroDTO macro, List<TerminalAssetRowDTO> assets) {
        List<TerminalSourceStatusDTO> list = new ArrayList<>();
        list.add(macroSource("BCB_SGS_SELIC", macro.selicMeta()));
        list.add(macroSource("BCB_SGS_IPCA", macro.ipca12m()));
        list.add(macroSource("BCB_PTAX", macro.ptaxVenda()));

        List<TerminalAssetRowDTO> marketAssets = assets.stream()
                .filter(a -> !"CASH".equals(a.assetClass()) && !"FIXED_INCOME".equals(a.assetClass()))
                .toList();

        long okCount = marketAssets.stream().filter(a -> "OK".equals(a.status())).count();
        long staleCount = marketAssets.stream().filter(a -> "STALE".equals(a.status())).count();
        long errorCount = marketAssets.stream().filter(a -> "ERROR".equals(a.status())).count();

        Instant latestYahooUpdate = marketAssets.stream()
                .map(TerminalAssetRowDTO::updatedAt)
                .filter(u -> u != null)
                .max(Comparator.naturalOrder())
                .orElse(null);

        String yahooStatus;
        boolean yahooStale = false;
        String yahooMsg;
        if (marketAssets.isEmpty()) {
            yahooStatus = "OK";
            yahooMsg = "Nenhum ativo de bolsa configurado.";
        } else if (okCount == 0 && staleCount == 0 && errorCount > 0) {
            yahooStatus = "ERROR";
            yahooMsg = "Falha em todos os " + errorCount + " ativos consultados.";
        } else if (staleCount > 0) {
            yahooStatus = "STALE";
            yahooStale = true;
            yahooMsg = okCount + " OK, " + staleCount + " em cache desatualizado, " + errorCount + " com erro.";
        } else if (errorCount > 0) {
            yahooStatus = "OK";
            yahooMsg = okCount + " OK, " + errorCount + " ticker(s) com erro isolado.";
        } else {
            yahooStatus = "OK";
            yahooMsg = okCount + " ativo(s) atualizado(s).";
        }
        list.add(new TerminalSourceStatusDTO("YAHOO_FINANCE", yahooStatus, latestYahooUpdate, yahooStale, yahooMsg));
        return list;
    }

    private TerminalSourceStatusDTO macroSource(String name, TerminalMacroIndicatorDTO ind) {
        if ("OK".equals(ind.status())) {
            return new TerminalSourceStatusDTO(name, "OK", ind.updatedAt(), false, "Atualizado.");
        }
        if ("STALE".equals(ind.status())) {
            return new TerminalSourceStatusDTO(name, "STALE", ind.updatedAt(), true,
                    "Usando último valor em cache (" + ind.errorMessage() + ")");
        }
        return new TerminalSourceStatusDTO(name, "ERROR", null, false, ind.errorMessage());
    }

    private String resolveYahooTickerFromPosition(AssetPositionDTO pos) {
        Asset dummy = Asset.builder()
                .ticker(pos.getTicker())
                .market(pos.getMarket() != null ? pos.getMarket() : MarketType.B3)
                .assetClass(pos.getAssetClass() != null ? pos.getAssetClass() : AssetClass.STOCKS_BR)
                .currency(pos.getCurrency() != null ? pos.getCurrency() : CurrencyType.BRL)
                .build();
        return YahooFinanceFallbackAdapter.resolveYahooTicker(dummy);
    }

    private String resolveYahooTickerForHistory(String ticker) {
        if (ticker.startsWith("^") || ticker.contains(".")) {
            return ticker;
        }
        // Tenta mapear contra a carteira real do usuário
        try {
            Long userId = currentUserProvider.getCurrentUserId();
            PortfolioSummaryDTO summary = portfolioService.getPortfolioSummaryForUser(userId, null, false);
            if (summary != null && summary.getPositions() != null) {
                for (AssetPositionDTO pos : summary.getPositions()) {
                    if (ticker.equalsIgnoreCase(pos.getTicker())) {
                        return resolveYahooTickerFromPosition(pos);
                    }
                }
            }
        } catch (Exception ignored) {
            // Segue heurística abaixo
        }
        if (ticker.matches("^[A-Z]{4}(3|4|5|6|11|34)$")) {
            return ticker + ".SA";
        }
        return ticker;
    }

    private BigDecimal safeGet(List<BigDecimal> list, int idx) {
        if (list == null || idx >= list.size()) return null;
        return list.get(idx);
    }

    private Long safeGetLong(List<Long> list, int idx) {
        if (list == null || idx >= list.size()) return null;
        return list.get(idx);
    }

    private String summarizeError(Exception ex) {
        String msg = ex.getMessage();
        if (msg == null || msg.isBlank()) return ex.getClass().getSimpleName();
        return msg.length() > 140 ? msg.substring(0, 140) : msg;
    }

    public record YahooQuoteSnapshot(
            BigDecimal price,
            BigDecimal previousClose,
            BigDecimal changePercent,
            BigDecimal dayHigh,
            BigDecimal dayLow,
            Long volume,
            String quoteDate,
            String currency,
            Instant updatedAt,
            boolean stale,
            String status,
            String errorMessage
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record YahooChartResponse(YahooChart chart) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record YahooChart(List<YahooResult> result) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record YahooResult(YahooMeta meta, List<Long> timestamp, YahooIndicators indicators) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record YahooMeta(
            BigDecimal regularMarketPrice,
            BigDecimal chartPreviousClose,
            BigDecimal previousClose,
            BigDecimal regularMarketDayHigh,
            BigDecimal regularMarketDayLow,
            Long regularMarketVolume,
            Long regularMarketTime,
            String currency
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record YahooIndicators(List<YahooQuoteSeries> quote) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record YahooQuoteSeries(
            List<BigDecimal> open,
            List<BigDecimal> high,
            List<BigDecimal> low,
            List<BigDecimal> close,
            List<Long> volume
    ) {}
}
