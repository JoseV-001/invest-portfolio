package com.invest.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.invest.domain.enums.AssetClass;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.MarketType;
import com.invest.dto.AssetPositionDTO;
import com.invest.dto.PortfolioSummaryDTO;
import com.invest.dto.terminal.TerminalHistoryResponseDTO;
import com.invest.dto.terminal.TerminalMacroDTO;
import com.invest.dto.terminal.TerminalMacroIndicatorDTO;
import com.invest.dto.terminal.TerminalSnapshotResponseDTO;
import com.invest.provider.bcb.BcbMacroClient;
import com.invest.security.CurrentUserProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class TerminalServiceTest {

    private CurrentUserProvider currentUserProvider;
    private PortfolioService portfolioService;
    private BcbMacroClient bcbMacroClient;
    private MockRestServiceServer mockServer;
    private TerminalService terminalService;

    @BeforeEach
    void setUp() {
        currentUserProvider = mock(CurrentUserProvider.class);
        portfolioService = mock(PortfolioService.class);
        bcbMacroClient = mock(BcbMacroClient.class);

        when(currentUserProvider.getCurrentUserId()).thenReturn(1L);
        when(bcbMacroClient.getMacro(false)).thenReturn(new TerminalMacroDTO(
                new TerminalMacroIndicatorDTO("SELIC_META", "Selic Meta", new BigDecimal("12.25"), "% a.a.", "18/12/2026", Instant.now(), false, "OK", null),
                new TerminalMacroIndicatorDTO("IPCA_12M", "IPCA 12M", new BigDecimal("4.87"), "% a.a.", "01/11/2026", Instant.now(), false, "OK", null),
                new TerminalMacroIndicatorDTO("PTAX_VENDA", "PTAX Venda", new BigDecimal("5.8129"), "BRL", "2026-12-26", Instant.now(), false, "OK", null)
        ));

        ObjectMapper om = new ObjectMapper().registerModule(new JavaTimeModule());
        TerminalCacheStore cacheStore = new TerminalCacheStore(om);
        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();

        terminalService = new TerminalService(
                currentUserProvider,
                portfolioService,
                bcbMacroClient,
                cacheStore,
                builder,
                "https://query1.finance.yahoo.com/v8/finance/chart",
                false
        );
    }

    @Test
    void snapshotIsolatesDelistedTickerErrorWithoutBreakingOthers() {
        AssetPositionDTO brokenPos = AssetPositionDTO.builder()
                .ticker("EMBR3")
                .name("Embraer Antigo")
                .assetClass(AssetClass.STOCKS_BR)
                .market(MarketType.B3)
                .currency(CurrencyType.BRL)
                .quantity(new BigDecimal("10"))
                .averagePrice(new BigDecimal("50.00"))
                .build();
        PortfolioSummaryDTO summary = PortfolioSummaryDTO.builder()
                .portfolioId(1L)
                .positions(List.of(brokenPos))
                .build();
        when(portfolioService.getPortfolioSummaryForUser(1L, null, false)).thenReturn(summary);

        mockServer.expect(requestTo(containsString("%5EBVSP")))
                .andRespond(withSuccess("""
                        {"chart":{"result":[{"meta":{"regularMarketPrice":128500.0,"currency":"BRL","regularMarketTime":1766700000},"indicators":{"quote":[{"close":[127000.0,128500.0]}]}}]}}
                        """, MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo(containsString("EMBR3.SA")))
                .andRespond(withServerError());

        TerminalSnapshotResponseDTO snap = terminalService.getSnapshot(false);

        assertThat(snap.assets()).hasSize(2);
        assertThat(snap.assets().get(0).ticker()).isEqualTo("^BVSP");
        assertThat(snap.assets().get(0).status()).isEqualTo("OK");
        assertThat(snap.assets().get(0).price()).isEqualByComparingTo(new BigDecimal("128500.0000"));

        assertThat(snap.assets().get(1).ticker()).isEqualTo("EMBR3");
        assertThat(snap.assets().get(1).status()).isEqualTo("ERROR");
        assertThat(snap.assets().get(1).price()).isNull();
    }

    @Test
    void historyReturnsOhlcPointsAndRejectsInvalidRange() {
        when(portfolioService.getPortfolioSummaryForUser(1L, null, false))
                .thenReturn(PortfolioSummaryDTO.builder().portfolioId(1L).positions(List.of()).build());

        mockServer.expect(requestTo(containsString("%5EBVSP")))
                .andRespond(withSuccess("""
                        {"chart":{"result":[{
                          "meta":{"currency":"BRL"},
                          "timestamp":[1766000000,1766086400],
                          "indicators":{"quote":[{
                            "open":[125000.0,126000.0],
                            "high":[126500.0,128000.0],
                            "low":[124500.0,125500.0],
                            "close":[126000.0,127260.0],
                            "volume":[1000,2000]
                          }]}
                        }]}}
                        """, MediaType.APPLICATION_JSON));

        TerminalHistoryResponseDTO history = terminalService.getHistory("^BVSP", "3mo", false);
        assertThat(history.status()).isEqualTo("OK");
        assertThat(history.points()).hasSize(2);
        assertThat(history.periodHigh()).isEqualByComparingTo(new BigDecimal("128000.0000"));
        assertThat(history.periodLow()).isEqualByComparingTo(new BigDecimal("124500.0000"));
        assertThat(history.periodChangePercent()).isEqualByComparingTo(new BigDecimal("1.00"));

        assertThatThrownBy(() -> terminalService.getHistory("^BVSP", "10y", false))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
