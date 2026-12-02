package com.invest.provider.bcb;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Cliente HTTP para a API SGS (Série 12 - Taxa CDI diária) do Banco Central do Brasil.
 */
@Component
public class BcbCdiClient {

    private static final Logger log = LoggerFactory.getLogger(BcbCdiClient.class);
    private static final DateTimeFormatter BCB_DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RestClient restClient;

    public BcbCdiClient(
            RestClient.Builder builder,
            @Value("${app.providers.bcb.base-url:https://api.bcb.gov.br/dados/serie/bcdata.sgs.12/dados}") String baseUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) Duration.ofSeconds(5).toMillis());
        requestFactory.setReadTimeout((int) Duration.ofSeconds(10).toMillis());

        this.restClient = builder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * Consulta e armazena em cache (Redis TTL 6h) as taxas diárias do CDI entre startDate e endDate (inclusive).
     */
    @Cacheable(value = "cdi_rates", key = "#startDate.toString() + '_' + #endDate.toString()")
    public ArrayList<DailyCdiRate> fetchDailyCdiRates(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null || startDate.isAfter(endDate)) {
            return new ArrayList<>();
        }

        String formattedStart = startDate.format(BCB_DATE_FMT);
        String formattedEnd = endDate.format(BCB_DATE_FMT);

        try {
            List<BcbSgsItem> response = fetchWithSingleRetry(formattedStart, formattedEnd);

            ArrayList<DailyCdiRate> rates = new ArrayList<>();
            if (response != null) {
                for (BcbSgsItem item : response) {
                    if (item.data() != null && item.valor() != null) {
                        LocalDate date = LocalDate.parse(item.data().trim(), BCB_DATE_FMT);
                        BigDecimal ratePercent = new BigDecimal(item.valor().trim());
                        rates.add(new DailyCdiRate(date, ratePercent));
                    }
                }
                rates.sort(Comparator.comparing(DailyCdiRate::date));
            }
            log.info("Série 12 BCB (CDI diário) carregada ({} a {}): {} dias úteis.",
                    formattedStart, formattedEnd, rates.size());
            return rates;
        } catch (HttpClientErrorException.NotFound notFound) {
            // BCB retorna 404 quando o intervalo solicitado ainda não possui dias úteis publicados (ex.: fim de semana/D0)
            log.debug("Sem dados publicados no BCB SGS 12 para {} a {}.", formattedStart, formattedEnd);
            return new ArrayList<>();
        }
    }

    private List<BcbSgsItem> fetchWithSingleRetry(String formattedStart, String formattedEnd) {
        try {
            return executeGet(formattedStart, formattedEnd);
        } catch (ResourceAccessException transientErr) {
            log.debug("Retry rápido ao consultar BCB SGS 12 após erro transitório de rede: {}", transientErr.getMessage());
            return executeGet(formattedStart, formattedEnd);
        }
    }

    private List<BcbSgsItem> executeGet(String formattedStart, String formattedEnd) {
        return restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .queryParam("formato", "json")
                        .queryParam("dataInicial", formattedStart)
                        .queryParam("dataFinal", formattedEnd)
                        .build())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    @CacheEvict(value = "cdi_rates", allEntries = true)
    public void evictCache() {
        log.info("Cache 'cdi_rates' (BCB CDI) limpo para atualização manual.");
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BcbSgsItem(String data, String valor) {}

    public record DailyCdiRate(LocalDate date, BigDecimal dailyRatePercent) implements Serializable {}
}
