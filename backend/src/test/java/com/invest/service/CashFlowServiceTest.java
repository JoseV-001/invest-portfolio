package com.invest.service;

import com.invest.domain.enums.BudgetAlertLevel;
import com.invest.domain.enums.CashFlowEntryStatus;
import com.invest.domain.enums.CashFlowEntryType;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.TransactionType;
import com.invest.domain.model.CashFlowEntry;
import com.invest.domain.model.Transaction;
import com.invest.dto.CashFlowEntryResponseDTO;
import com.invest.dto.CashFlowInstallmentBatchRequestDTO;
import com.invest.dto.CashFlowSummaryDTO;
import com.invest.repository.CashFlowEntryRepository;
import com.invest.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CashFlowServiceTest {

    @Mock
    private CashFlowEntryRepository cashFlowEntryRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private CurrencyService currencyService;

    private CashFlowService cashFlowService;

    @BeforeEach
    void setUp() {
        cashFlowService = new CashFlowService(cashFlowEntryRepository, transactionRepository, currencyService);
    }

    @Test
    void shouldHandleZeroIncomeSafelyWithoutArithmeticException() {
        when(cashFlowEntryRepository.findByCompetenceOrderByEntryDateDescIdDesc("2026-12"))
                .thenReturn(List.of());
        when(transactionRepository.findByTypeAndTransactionDateRange(eq(TransactionType.BUY), any(), any()))
                .thenReturn(List.of());

        CashFlowSummaryDTO emptySummary = cashFlowService.getSummary("2026-12");
        assertThat(emptySummary.commitmentPercent()).isEqualByComparingTo("0.00");
        assertThat(emptySummary.budgetAlert().level()).isEqualTo(BudgetAlertLevel.HEALTHY);

        CashFlowEntry expenseOnly = CashFlowEntry.builder()
                .id(1L).competence("2026-12").description("Aluguel").category("Moradia")
                .entryType(CashFlowEntryType.FIXED_EXPENSE).amount(new BigDecimal("1500.00"))
                .entryDate(LocalDate.of(2026, 12, 5)).status(CashFlowEntryStatus.PENDING)
                .build();
        when(cashFlowEntryRepository.findByCompetenceOrderByEntryDateDescIdDesc("2026-12"))
                .thenReturn(List.of(expenseOnly));

        CashFlowSummaryDTO exceededSummary = cashFlowService.getSummary("2026-12");
        assertThat(exceededSummary.commitmentPercent()).isEqualByComparingTo("100.00");
        assertThat(exceededSummary.budgetAlert().level()).isEqualTo(BudgetAlertLevel.EXCEEDED);
    }

    @Test
    void shouldCalculateProgressiveBudgetAlertTiersAndWalletIntegration() {
        CashFlowEntry salary = CashFlowEntry.builder()
                .id(1L).competence("2026-12").description("Salário").category("Renda")
                .entryType(CashFlowEntryType.INCOME).amount(new BigDecimal("10000.00"))
                .entryDate(LocalDate.of(2026, 12, 1)).status(CashFlowEntryStatus.PAID).build();
        CashFlowEntry rent = CashFlowEntry.builder()
                .id(2L).competence("2026-12").description("Aluguel").category("Moradia")
                .entryType(CashFlowEntryType.FIXED_EXPENSE).amount(new BigDecimal("6500.00"))
                .entryDate(LocalDate.of(2026, 12, 5)).status(CashFlowEntryStatus.PAID).build();
        CashFlowEntry sub = CashFlowEntry.builder()
                .id(3L).competence("2026-12").description("Streaming").category("Assinaturas")
                .entryType(CashFlowEntryType.SUBSCRIPTION).amount(new BigDecimal("1000.00"))
                .entryDate(LocalDate.of(2026, 12, 10)).status(CashFlowEntryStatus.PENDING).build();

        Transaction buyBrl = Transaction.builder()
                .type(TransactionType.BUY).currency(CurrencyType.BRL)
                .totalAmount(new BigDecimal("1500.00"))
                .transactionDate(Instant.parse("2026-12-05T15:00:00Z")).build();

        when(cashFlowEntryRepository.findByCompetenceOrderByEntryDateDescIdDesc("2026-12"))
                .thenReturn(List.of(salary, rent, sub));
        when(transactionRepository.findByTypeAndTransactionDateRange(eq(TransactionType.BUY), any(), any()))
                .thenReturn(List.of(buyBrl));

        CashFlowSummaryDTO summary = cashFlowService.getSummary("2026-12");

        assertThat(summary.totalIncome()).isEqualByComparingTo("10000.00");
        assertThat(summary.totalExpenses()).isEqualByComparingTo("7500.00");
        assertThat(summary.totalInvested()).isEqualByComparingTo("1500.00");
        assertThat(summary.freeBalance()).isEqualByComparingTo("1000.00");
        assertThat(summary.commitmentPercent()).isEqualByComparingTo("75.00");
        assertThat(summary.budgetAlert().level()).isEqualTo(BudgetAlertLevel.WARNING);
        assertThat(summary.budgetAlert().message()).contains("75.00%");

        assertThat(CashFlowService.buildBudgetAlert(new BigDecimal("69.99")).level()).isEqualTo(BudgetAlertLevel.HEALTHY);
        assertThat(CashFlowService.buildBudgetAlert(new BigDecimal("90.00")).level()).isEqualTo(BudgetAlertLevel.CRITICAL);
        assertThat(CashFlowService.buildBudgetAlert(new BigDecimal("100.00")).level()).isEqualTo(BudgetAlertLevel.EXCEEDED);
    }

    @Test
    void shouldCreateInstallmentsAtomicallyAdjustingRoundingRemainderOnFirstInstallment() {
        CashFlowInstallmentBatchRequestDTO req = new CashFlowInstallmentBatchRequestDTO(
                "Notebook Dev", "Eletrônicos", new BigDecimal("100.00"), 3, "2026-12", 15);

        when(cashFlowEntryRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        List<CashFlowEntryResponseDTO> saved = cashFlowService.createInstallmentsBatch(req);

        assertThat(saved).hasSize(3);
        assertThat(saved.get(0).competence()).isEqualTo("2026-12");
        assertThat(saved.get(1).competence()).isEqualTo("2027-01");
        assertThat(saved.get(2).competence()).isEqualTo("2027-02");
        assertThat(saved.get(0).amount()).isEqualByComparingTo("33.34");
        assertThat(saved.get(1).amount()).isEqualByComparingTo("33.33");
        assertThat(saved.get(2).amount()).isEqualByComparingTo("33.33");
        assertThat(saved.get(0).installmentGroupId()).isNotBlank();
        assertThat(saved.get(1).installmentGroupId()).isEqualTo(saved.get(0).installmentGroupId());
    }

    @Test
    void shouldCloneRecurringEntriesIdempotently() {
        CashFlowEntry netflix = CashFlowEntry.builder()
                .id(10L).competence("2026-11").description("Netflix").category("Assinaturas")
                .entryType(CashFlowEntryType.SUBSCRIPTION).amount(new BigDecimal("55.90"))
                .entryDate(LocalDate.of(2026, 11, 10)).dueDay(10)
                .recurring(true).activeRecurrence(true).build();

        when(cashFlowEntryRepository.findByCompetenceAndRecurringTrueAndActiveRecurrenceTrueAndEntryTypeIn(
                eq("2026-11"), any())).thenReturn(List.of(netflix));
        when(cashFlowEntryRepository.existsByCompetenceAndDescriptionIgnoreCaseAndEntryTypeAndAmount(
                "2026-12", "Netflix", CashFlowEntryType.SUBSCRIPTION, new BigDecimal("55.90")))
                .thenReturn(false);
        when(cashFlowEntryRepository.save(any(CashFlowEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        List<CashFlowEntryResponseDTO> cloned = cashFlowService.cloneRecurringEntries("2026-12");

        assertThat(cloned).hasSize(1);
        assertThat(cloned.get(0).competence()).isEqualTo("2026-12");
        assertThat(cloned.get(0).status()).isEqualTo(CashFlowEntryStatus.PENDING);

        ArgumentCaptor<CashFlowEntry> captor = ArgumentCaptor.forClass(CashFlowEntry.class);
        verify(cashFlowEntryRepository).save(captor.capture());
        assertThat(captor.getValue().getEntryDate()).isEqualTo(LocalDate.of(2026, 12, 10));
    }
}
