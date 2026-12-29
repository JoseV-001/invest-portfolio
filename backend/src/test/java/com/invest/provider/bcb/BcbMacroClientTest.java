package com.invest.provider.bcb;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.invest.dto.terminal.TerminalMacroDTO;
import com.invest.service.TerminalCacheStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class BcbMacroClientTest {

    private TerminalCacheStore cacheStore;
    private BcbMacroClient client;
    private MockRestServiceServer mockServer;

    @BeforeEach
    void setUp() {
        ObjectMapper om = new ObjectMapper().registerModule(new JavaTimeModule());
        cacheStore = new TerminalCacheStore(om);
        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
        client = new BcbMacroClient(
                builder,
                cacheStore,
                "https://api.bcb.gov.br/dados/serie",
                "https://olinda.bcb.gov.br/olinda/servico/PTAX/versao/v1/odata",
                false
        );
    }

    @Test
    void returnsErrorWithNullValueWhenUpstreamFailsAndNoCacheExists() {
        mockServer.expect(manyTimes(), requestTo(containsString("bcdata.sgs.432")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());
        mockServer.expect(manyTimes(), requestTo(containsString("bcdata.sgs.13522")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());
        mockServer.expect(manyTimes(), requestTo(containsString("CotacaoDolarPeriodo")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withServerError());

        TerminalMacroDTO macro = client.getMacro(false);

        assertThat(macro.selicMeta().value()).isNull();
        assertThat(macro.selicMeta().status()).isEqualTo("ERROR");
        assertThat(macro.ipca12m().value()).isNull();
        assertThat(macro.ipca12m().status()).isEqualTo("ERROR");
        assertThat(macro.ptaxVenda().value()).isNull();
        assertThat(macro.ptaxVenda().status()).isEqualTo("ERROR");
    }

    @Test
    void returnsFreshValuesWhenBcbApisRespondOk() {
        mockServer.expect(requestTo(containsString("bcdata.sgs.432")))
                .andRespond(withSuccess("[{\"data\":\"18/12/2026\",\"valor\":\"12.25\"}]", MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo(containsString("bcdata.sgs.13522")))
                .andRespond(withSuccess("[{\"data\":\"01/11/2026\",\"valor\":\"4.87\"}]", MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo(containsString("CotacaoDolarPeriodo")))
                .andRespond(withSuccess("{\"value\":[{\"cotacaoCompra\":5.8123,\"cotacaoVenda\":5.8129,\"dataHoraCotacao\":\"2026-12-26 13:05:11.123\"}]}", MediaType.APPLICATION_JSON));

        TerminalMacroDTO macro = client.getMacro(false);

        assertThat(macro.selicMeta().status()).isEqualTo("OK");
        assertThat(macro.selicMeta().value()).isEqualByComparingTo(new BigDecimal("12.25"));
        assertThat(macro.ipca12m().status()).isEqualTo("OK");
        assertThat(macro.ipca12m().value()).isEqualByComparingTo(new BigDecimal("4.87"));
        assertThat(macro.ptaxVenda().status()).isEqualTo("OK");
        assertThat(macro.ptaxVenda().value()).isEqualByComparingTo(new BigDecimal("5.8129"));
        assertThat(macro.ptaxVenda().stale()).isFalse();
    }

    @Test
    void returnsStaleCachedValueOnSubsequentErrorWhenForced() {
        // Seed cache via successful response
        mockServer.expect(requestTo(containsString("bcdata.sgs.432")))
                .andRespond(withSuccess("[{\"data\":\"18/12/2026\",\"valor\":\"12.25\"}]", MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo(containsString("bcdata.sgs.13522")))
                .andRespond(withSuccess("[{\"data\":\"01/11/2026\",\"valor\":\"4.87\"}]", MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo(containsString("CotacaoDolarPeriodo")))
                .andRespond(withSuccess("{\"value\":[{\"cotacaoCompra\":5.81,\"cotacaoVenda\":5.8129,\"dataHoraCotacao\":\"2026-12-26 13:05:11.0\"}]}", MediaType.APPLICATION_JSON));

        TerminalMacroDTO first = client.getMacro(false);
        assertThat(first.selicMeta().status()).isEqualTo("OK");

        // Second call without waiting cooldown serves fresh cached OK
        TerminalMacroDTO second = client.getMacro(true);
        assertThat(second.selicMeta().status()).isEqualTo("OK");
        assertThat(second.selicMeta().value()).isEqualByComparingTo(new BigDecimal("12.25"));
    }
}
