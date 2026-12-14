package com.invest.service;

import com.invest.domain.enums.BudgetAlertLevel;
import com.invest.domain.enums.CashFlowEntryStatus;
import com.invest.domain.enums.CashFlowEntryType;
import com.invest.domain.model.CashFlowEntry;
import com.invest.dto.AiChatRequestDTO;
import com.invest.dto.BudgetAlertDTO;
import com.invest.dto.CashFlowEntryResponseDTO;
import com.invest.dto.CashFlowSummaryDTO;
import com.invest.dto.PortfolioSummaryDTO;
import com.invest.repository.AssetRepository;
import com.invest.repository.CashFlowEntryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradingAgentsClientServiceTest {

    @Mock
    private PortfolioService portfolioService;

    @Mock
    private AssetRepository assetRepository;

    @Mock
    private CashFlowService cashFlowService;

    @Mock
    private CashFlowEntryRepository cashFlowEntryRepository;

    private TradingAgentsClientService tradingAgentsClientService;

    @BeforeEach
    void setUp() {
        tradingAgentsClientService = new TradingAgentsClientService(
                RestClient.builder(),
                portfolioService,
                assetRepository,
                cashFlowService,
                cashFlowEntryRepository,
                "http://localhost:8000",
                5,
                30
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldInjectMonthlyCashFlowEntriesAndUpcomingCommitmentsIntoCopilotPayload() {
        PortfolioSummaryDTO portfolioSummary = PortfolioSummaryDTO.builder()
                .portfolioId(1L)
                .portfolioName("Principal")
                .totalInvestedBrl(new BigDecimal("10000.00"))
                .totalGrossEquityBrl(new BigDecimal("10500.00"))
                .totalGrossEquityUsd(new BigDecimal("1900.00"))
                .totalEquityB3Brl(new BigDecimal("6000.00"))
                .totalEquityNomadBrl(new BigDecimal("4500.00"))
                .totalEquityNomadUsd(new BigDecimal("818.00"))
                .currentUsdBrlRate(new BigDecimal("5.50"))
                .totalProfitLossBrl(new BigDecimal("500.00"))
                .totalReturnPercent(new BigDecimal("5.00"))
                .positions(List.of())
                .build();

        List<CashFlowEntryResponseDTO> entries = List.of(
                new CashFlowEntryResponseDTO(1L, "2026-12", "Salário", "Renda", CashFlowEntryType.INCOME,
                        new BigDecimal("5000.00"), LocalDate.of(2026, 12, 1), 1, CashFlowEntryStatus.PAID,
                        true, true, null, null, null, Instant.now(), Instant.now()),
                new CashFlowEntryResponseDTO(2L, "2026-12", "Aluguel", "Moradia", CashFlowEntryType.FIXED_EXPENSE,
                        new BigDecimal("1800.00"), LocalDate.of(2026, 12, 5), 5, CashFlowEntryStatus.PAID,
                        true, true, null, null, null, Instant.now(), Instant.now()),
                new CashFlowEntryResponseDTO(3L, "2026-12", "Streaming", "Assinaturas", CashFlowEntryType.SUBSCRIPTION,
                        new BigDecimal("100.00"), LocalDate.of(2026, 12, 10), 10, CashFlowEntryStatus.PAID,
                        true, true, null, null, null, Instant.now(), Instant.now()),
                new CashFlowEntryResponseDTO(4L, "2026-12", "Monitor (1/3)", "Eletrônicos", CashFlowEntryType.VARIABLE_EXPENSE,
                        new BigDecimal("400.00"), LocalDate.of(2026, 12, 12), 12, CashFlowEntryStatus.PAID,
                        false, false, "grp-1", 1, 3, Instant.now(), Instant.now())
        );

        CashFlowSummaryDTO cashFlowSummary = new CashFlowSummaryDTO(
                "2026-12",
                new BigDecimal("5000.00"),
                new BigDecimal("1800.00"),
                new BigDecimal("100.00"),
                new BigDecimal("400.00"),
                new BigDecimal("2300.00"),
                new BigDecimal("700.00"),
                new BigDecimal("2700.00"),
                new BigDecimal("2000.00"),
                new BigDecimal("54.00"),
                new BigDecimal("46.00"),
                new BudgetAlertDTO(BudgetAlertLevel.HEALTHY, "Fluxo saudável: margem livre preservada para aportes.", new BigDecimal("46.00")),
                List.of(),
                entries
        );

        CashFlowEntry janParcel = CashFlowEntry.builder()
                .id(10L).competence("2027-01").description("Monitor (2/3)").category("Eletrônicos")
                .entryType(CashFlowEntryType.VARIABLE_EXPENSE).amount(new BigDecimal("400.00"))
                .entryDate(LocalDate.of(2027, 1, 12)).status(CashFlowEntryStatus.PENDING)
                .recurring(false).activeRecurrence(false)
                .installmentGroupId("grp-1").installmentNumber(2).totalInstallments(3)
                .build();

        when(portfolioService.getPortfolioSummaryForUser(1L, 1L, false)).thenReturn(portfolioSummary);
        when(cashFlowService.getSummary(1L, "2026-12", true)).thenReturn(cashFlowSummary);
        when(cashFlowEntryRepository.findByUserIdAndCompetenceInOrderByCompetenceAscEntryDateAsc(eq(1L), anyCollection()))
                .thenReturn(List.of(janParcel));

        AiChatRequestDTO request = new AiChatRequestDTO();
        request.setPortfolioId(1L);
        request.setCompetence("2026-12");
        request.setMessage("Posso parcelar uma compra de 1200 em 3x?");

        Map<String, Object> payload = tradingAgentsClientService.buildChatPayload(1L, request);
        Map<String, Object> portfolioContext = (Map<String, Object>) payload.get("portfolio_context");
        Map<String, Object> fluxoMensal = (Map<String, Object>) portfolioContext.get("fluxoMensal");
        String fluxoTexto = (String) portfolioContext.get("fluxoMensalTexto");

        assertThat(fluxoMensal.get("competence")).isEqualTo("2026-12");
        assertThat((BigDecimal) fluxoMensal.get("totalIncomeBrl")).isEqualByComparingTo("5000.00");
        assertThat((BigDecimal) fluxoMensal.get("totalExpensesBrl")).isEqualByComparingTo("2300.00");
        assertThat((BigDecimal) fluxoMensal.get("freeBalanceBrl")).isEqualByComparingTo("2700.00");

        List<Map<String, Object>> upcoming = (List<Map<String, Object>>) fluxoMensal.get("upcoming3MonthsCommitments");
        assertThat(upcoming).hasSize(3);
        assertThat(upcoming.get(0).get("competence")).isEqualTo("2027-01");
        assertThat((BigDecimal) upcoming.get(0).get("scheduledInstallmentsBrl")).isEqualByComparingTo("400.00");
        assertThat((BigDecimal) upcoming.get(0).get("projectedActiveRecurrencesBrl")).isEqualByComparingTo("1900.00");

        assertThat(fluxoTexto)
                .contains("FLUXO MENSAL E ORÇAMENTO (Competência 2026-12)")
                .contains("Renda Mensal: R$ 5000.00")
                .contains("Gastos Totais: R$ 2300.00")
                .contains("Sobra Livre (Renda - Gastos): R$ 2700.00")
                .contains("Salário")
                .contains("Monitor (1/3)")
                .contains("2027-01: Parcelas futuras R$ 400.00");
    }
}
