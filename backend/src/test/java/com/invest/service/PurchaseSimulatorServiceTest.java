package com.invest.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.invest.domain.enums.BudgetAlertLevel;
import com.invest.domain.enums.CashFlowEntryType;
import com.invest.domain.model.CashFlowEntry;
import com.invest.dto.PurchaseSimulationRequestDTO;
import com.invest.dto.PurchaseSimulationResponseDTO;
import com.invest.provider.ai.PurchaseAdvisorClient;
import com.invest.repository.CashFlowEntryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PurchaseSimulatorServiceTest {

    @Mock
    private CashFlowEntryRepository cashFlowEntryRepository;

    private PurchaseSimulatorService purchaseSimulatorService;

    @BeforeEach
    void setUp() {
        PurchaseAdvisorClient fallbackClient = new PurchaseAdvisorClient(
                RestClient.builder(), new ObjectMapper(), "https://api.openai.com/v1", "", "gpt-4o-mini");
        purchaseSimulatorService = new PurchaseSimulatorService(cashFlowEntryRepository, fallbackClient);
    }

    @Test
    void shouldProjectInstallmentsAndReturnDeterministicFallbackWithPracticalAdvice() {
        CashFlowEntry income = CashFlowEntry.builder()
                .competence("2026-12").description("Salário").category("Renda")
                .entryType(CashFlowEntryType.INCOME).amount(new BigDecimal("5000.00"))
                .entryDate(LocalDate.of(2026, 12, 1)).build();
        CashFlowEntry fixed = CashFlowEntry.builder()
                .competence("2026-12").description("Aluguel").category("Moradia")
                .entryType(CashFlowEntryType.FIXED_EXPENSE).amount(new BigDecimal("3500.00"))
                .entryDate(LocalDate.of(2026, 12, 5)).recurring(true).activeRecurrence(true).build();

        when(cashFlowEntryRepository.findByUserIdAndCompetenceInOrderByCompetenceAscEntryDateAsc(eq(1L), any()))
                .thenReturn(List.of(income, fixed));

        PurchaseSimulationRequestDTO req = new PurchaseSimulationRequestDTO(
                "Console Next-Gen",
                new BigDecimal("3000.00"),
                3,
                "Entretenimento",
                "2026-12"
        );

        PurchaseSimulationResponseDTO res = purchaseSimulatorService.simulatePurchase(1L, req);

        assertThat(res.installmentAmount()).isEqualByComparingTo("1000.00");
        assertThat(res.incomeImpactPercent()).isEqualByComparingTo("20.00");
        assertThat(res.projectedCommitmentPercent()).isEqualByComparingTo("90.00");
        assertThat(res.projectedAlertLevel()).isEqualTo(BudgetAlertLevel.CRITICAL);
        assertThat(res.monthlyProjections()).hasSize(3);
        assertThat(res.aiPowered()).isFalse();
        assertThat(res.practicalAdvice()).isNotBlank();
        assertThat(res.irresponsibilityIndex()).isBetween(65, 84);
    }
}
