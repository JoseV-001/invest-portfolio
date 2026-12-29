package com.invest.provider.bcb;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.invest.dto.terminal.TerminalMacroDTO;
import com.invest.dto.terminal.TerminalMacroIndicatorDTO;
import com.invest.service.TerminalCacheStore;
import com.invest.service.TerminalCacheStore.CachedEntry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Cliente HTTP para indicadores macroeconômicos oficiais do Banco Central do Brasil:
 * - Selic Meta (SGS 432)
 * - IPCA 12 meses (SGS 13522)
 * - Dólar PTAX venda (API Olinda)
 *
 * Regra estrita: nunca inventa valores em caso de falha; mantém o último valor válido em cache
 * sinalizado como stale=true ou retorna value=null com status="ERROR".
 */
@Component
public class BcbMacroClient {

    private static final Logger log = LoggerFactory.getLogger(BcbMacroClient.class);
    private static final ZoneId BRT = ZoneId.of("America/Sao_Paulo");
    private static final Duration MACRO_SOFT_TTL = Duration.ofHours(6);
    private static final DateTimeFormatter PTAX_PARAM_FMT = DateTimeFormatter.ofPattern("MM-dd-yyyy");

    private final RestClient sgsClient;
    private final RestClient ptaxClient;
    private final TerminalCacheStore cacheStore;

    @Autowired
    public BcbMacroClient(
            RestClient.Builder builder,
            TerminalCacheStore cacheStore,
            @Value("${app.providers.bcb.sgs-base-url:https://api.bcb.gov.br/dados/serie}") String sgsBaseUrl,
            @Value("${app.providers.bcb.ptax-base-url:https://olinda.bcb.gov.br/olinda/servico/PTAX/versao/v1/odata}") String ptaxBaseUrl) {
        this(builder, cacheStore, sgsBaseUrl, ptaxBaseUrl, true);
    }

    BcbMacroClient(
            RestClient.Builder builder,
            TerminalCacheStore cacheStore,
            String sgsBaseUrl,
            String ptaxBaseUrl,
            boolean configureTimeouts) {
        this.cacheStore = cacheStore;
        RestClient.Builder sgsBuilder = builder.clone().baseUrl(sgsBaseUrl);
        RestClient.Builder ptaxBuilder = builder.clone().baseUrl(ptaxBaseUrl);
        if (configureTimeouts) {
            SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
            requestFactory.setConnectTimeout((int) Duration.ofSeconds(5).toMillis());
            requestFactory.setReadTimeout((int) Duration.ofSeconds(8).toMillis());
            sgsBuilder.requestFactory(requestFactory);
            ptaxBuilder.requestFactory(requestFactory);
        }
        this.sgsClient = sgsBuilder.build();
        this.ptaxClient = ptaxBuilder.build();
    }

    public TerminalMacroDTO getMacro(boolean forceRefresh) {
        TerminalMacroIndicatorDTO selic = loadIndicator(
                "macro:selic",
                "SELIC_META",
                "Selic Meta",
                "% a.a.",
                forceRefresh,
                () -> fetchSgsLatest("432", "SELIC_META", "Selic Meta", "% a.a.")
        );
        TerminalMacroIndicatorDTO ipca = loadIndicator(
                "macro:ipca12m",
                "IPCA_12M",
                "IPCA 12M",
                "% a.a.",
                forceRefresh,
                () -> fetchSgsLatest("13522", "IPCA_12M", "IPCA 12M", "% a.a.")
        );
        TerminalMacroIndicatorDTO ptax = loadIndicator(
                "macro:ptax",
                "PTAX_VENDA",
                "PTAX Venda",
                "BRL",
                forceRefresh,
                this::fetchPtaxVendaLatest
        );
        return new TerminalMacroDTO(selic, ipca, ptax);
    }

    private TerminalMacroIndicatorDTO loadIndicator(
            String cacheKey,
            String key,
            String label,
            String unit,
            boolean forceRefresh,
            Supplier<TerminalMacroIndicatorDTO> fetcher) {
        Optional<CachedEntry<TerminalMacroIndicatorDTO>> cachedOpt =
                cacheStore.get(cacheKey, TerminalMacroIndicatorDTO.class);

        boolean shouldFetch = cachedOpt.isEmpty()
                || !cacheStore.isFresh(cachedOpt.get(), MACRO_SOFT_TTL)
                || (forceRefresh && cacheStore.canForceRefresh(cachedOpt.get(), TerminalCacheStore.FORCE_REFRESH_COOLDOWN));

        if (!shouldFetch) {
            TerminalMacroIndicatorDTO c = cachedOpt.get().payload();
            return new TerminalMacroIndicatorDTO(
                    c.key(), c.label(), c.value(), c.unit(), c.referenceDate(),
                    cachedOpt.get().updatedAt(), false, "OK", null
            );
        }

        try {
            TerminalMacroIndicatorDTO fresh = fetcher.get();
            CachedEntry<TerminalMacroIndicatorDTO> saved = cacheStore.put(cacheKey, fresh, forceRefresh);
            return new TerminalMacroIndicatorDTO(
                    fresh.key(), fresh.label(), fresh.value(), fresh.unit(), fresh.referenceDate(),
                    saved.updatedAt(), false, "OK", null
            );
        } catch (Exception ex) {
            String reason = summarizeError(ex);
            log.warn("Falha ao consultar indicador BCB {} ({}).", key, reason);
            if (cachedOpt.isPresent()) {
                TerminalMacroIndicatorDTO old = cachedOpt.get().payload();
                return new TerminalMacroIndicatorDTO(
                        old.key(), old.label(), old.value(), old.unit(), old.referenceDate(),
                        cachedOpt.get().updatedAt(), true, "STALE", reason
                );
            }
            return new TerminalMacroIndicatorDTO(
                    key, label, null, unit, null,
                    null, false, "ERROR", reason
            );
        }
    }

    private TerminalMacroIndicatorDTO fetchSgsLatest(String serieCode, String key, String label, String unit) {
        List<BcbSgsItem> response = withSingleRetry(() -> sgsClient.get()
                .uri("/bcdata.sgs.{serie}/dados/ultimos/1?formato=json", serieCode)
                .retrieve()
                .body(new ParameterizedTypeReference<List<BcbSgsItem>>() {}));

        if (response == null || response.isEmpty()) {
            throw new IllegalStateException("BCB SGS " + serieCode + " retornou vazio.");
        }
        BcbSgsItem item = response.get(0);
        if (item.valor() == null || item.valor().isBlank()) {
            throw new IllegalStateException("BCB SGS " + serieCode + " retornou valor nulo.");
        }
        BigDecimal value = new BigDecimal(item.valor().trim().replace(",", "."))
                .setScale(2, RoundingMode.HALF_UP);
        return new TerminalMacroIndicatorDTO(
                key, label, value, unit, item.data() != null ? item.data().trim() : null,
                Instant.now(), false, "OK", null
        );
    }

    private TerminalMacroIndicatorDTO fetchPtaxVendaLatest() {
        LocalDate end = LocalDate.now(BRT);
        LocalDate start = end.minusDays(7);
        String startStr = start.format(PTAX_PARAM_FMT);
        String endStr = end.format(PTAX_PARAM_FMT);

        PtaxResponse response = withSingleRetry(() -> ptaxClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/CotacaoDolarPeriodo(dataInicial=@dataInicial,dataFinalCotacao=@dataFinalCotacao)")
                        .queryParam("@dataInicial", "'" + startStr + "'")
                        .queryParam("@dataFinalCotacao", "'" + endStr + "'")
                        .queryParam("$orderby", "dataHoraCotacao desc")
                        .queryParam("$top", "1")
                        .queryParam("$format", "json")
                        .build())
                .retrieve()
                .body(PtaxResponse.class));

        if (response == null || response.value() == null || response.value().isEmpty()) {
            throw new IllegalStateException("BCB PTAX retornou vazio na janela dos últimos 7 dias.");
        }
        PtaxItem item = response.value().get(0);
        if (item.cotacaoVenda() == null) {
            throw new IllegalStateException("BCB PTAX retornou cotacaoVenda nula.");
        }
        BigDecimal value = item.cotacaoVenda().setScale(4, RoundingMode.HALF_UP);
        String refDate = item.dataHoraCotacao() != null && item.dataHoraCotacao().length() >= 10
                ? item.dataHoraCotacao().substring(0, 10)
                : end.toString();

        return new TerminalMacroIndicatorDTO(
                "PTAX_VENDA", "PTAX Venda", value, "BRL", refDate,
                Instant.now(), false, "OK", null
        );
    }

    private <T> T withSingleRetry(Supplier<T> call) {
        try {
            return call.get();
        } catch (ResourceAccessException transientErr) {
            return call.get();
        }
    }

    private String summarizeError(Exception ex) {
        String msg = ex.getMessage();
        if (msg == null || msg.isBlank()) {
            return ex.getClass().getSimpleName();
        }
        return msg.length() > 140 ? msg.substring(0, 140) : msg;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BcbSgsItem(String data, String valor) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PtaxResponse(List<PtaxItem> value) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PtaxItem(BigDecimal cotacaoCompra, BigDecimal cotacaoVenda, String dataHoraCotacao) {}
}
