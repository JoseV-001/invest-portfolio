package com.invest.service;

import com.invest.domain.enums.BudgetAlertLevel;
import com.invest.domain.enums.CashFlowEntryStatus;
import com.invest.domain.enums.CashFlowEntryType;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.InstallmentInterestMode;
import com.invest.domain.enums.TransactionType;
import com.invest.domain.model.CashFlowEntry;
import com.invest.domain.model.Transaction;
import com.invest.dto.CashFlowEntryResponseDTO;
import com.invest.dto.CashFlowInstallmentBatchRequestDTO;
import com.invest.dto.CashFlowSummaryDTO;
import com.invest.repository.CashFlowEntryRepository;
import com.invest.domain.model.User;
import com.invest.repository.TransactionRepository;
import com.invest.repository.UserRepository;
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

    @Mock
    private UserRepository userRepository;

    private CashFlowService cashFlowService;

    @BeforeEach
    void setUp() {
        cashFlowService = new CashFlowService(cashFlowEntryRepository, transactionRepository, currencyService, userRepository);
    }

    @Test
    void shouldHandleZeroIncomeSafelyWithoutArithmeticException() {
        when(cashFlowEntryRepository.findByUserIdAndCompetenceOrderByEntryDateDescIdDesc(1L, "2026-12"))
                .thenReturn(List.of());
        when(transactionRepository.findByOwnerIdAndTransactionDateRange(eq(1L), any(), any()))
                .thenReturn(List.of());

        CashFlowSummaryDTO emptySummary = cashFlowService.getSummary(1L, "2026-12", true);
        assertThat(emptySummary.commitmentPercent()).isEqualByComparingTo("0.00");
        assertThat(emptySummary.budgetAlert().level()).isEqualTo(BudgetAlertLevel.HEALTHY);

        CashFlowEntry expenseOnly = CashFlowEntry.builder()
                .id(1L).competence("2026-12").description("Aluguel").category("Moradia")
                .entryType(CashFlowEntryType.FIXED_EXPENSE).amount(new BigDecimal("1500.00"))
                .entryDate(LocalDate.of(2026, 12, 5)).status(CashFlowEntryStatus.PENDING)
                .build();
        when(cashFlowEntryRepository.findByUserIdAndCompetenceOrderByEntryDateDescIdDesc(1L, "2026-12"))
                .thenReturn(List.of(expenseOnly));

        CashFlowSummaryDTO exceededSummary = cashFlowService.getSummary(1L, "2026-12", true);
        assertThat(exceededSummary.commitmentPercent()).isEqualByComparingTo("100.00");
        assertThat(exceededSummary.budgetAlert().level()).isEqualTo(BudgetAlertLevel.EXCEEDED);
    }

    @Test
    void shouldCalculateProgressiveBudgetAlertTiersAndWalletIntegration() {
        CashFlowEntry salary = CashFlowEntry.builder()
                .id(1L).competence("2026-12").description("SalÃ¡rio").category("Renda")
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

        when(cashFlowEntryRepository.findByUserIdAndCompetenceOrderByEntryDateDescIdDesc(1L, "2026-12"))
                .thenReturn(List.of(salary, rent, sub));
        when(transactionRepository.findByOwnerIdAndTransactionDateRange(eq(1L), any(), any()))
                .thenReturn(List.of(buyBrl));

        CashFlowSummaryDTO summary = cashFlowService.getSummary(1L, "2026-12", true);

        assertThat(summary.totalIncome()).isEqualByComparingTo("10000.00");
        assertThat(summary.totalExpenses()).isEqualByComparingTo("7500.00");
        assertThat(summary.totalInvested()).isEqualByComparingTo("1500.00");
        assertThat(summary.freeBalance()).isEqualByComparingTo("2500.00");
        assertThat(summary.balanceAfterInvestments()).isEqualByComparingTo("1000.00");
        assertThat(cashFlowService.getSummary(1L, "2026-12", false).totalInvested()).isEqualByComparingTo("0.00");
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
                "Notebook Dev", "EletrÃ´nicos", new BigDecimal("100.00"), 3, "2026-12", 15, null, null, null);

        when(cashFlowEntryRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        List<CashFlowEntryResponseDTO> saved = cashFlowService.createInstallmentsBatch(1L, req);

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

        when(cashFlowEntryRepository.findByUserIdAndCompetenceAndRecurringTrueAndActiveRecurrenceTrueAndEntryTypeIn(
                eq(1L), eq("2026-11"), any())).thenReturn(List.of(netflix));
        when(cashFlowEntryRepository.existsByUserIdAndCompetenceAndDescriptionIgnoreCaseAndEntryTypeAndAmount(
                1L, "2026-12", "Netflix", CashFlowEntryType.SUBSCRIPTION, new BigDecimal("55.90")))
                .thenReturn(false);
        when(cashFlowEntryRepository.save(any(CashFlowEntry.class))).thenAnswer(inv -> inv.getArgument(0));

        List<CashFlowEntryResponseDTO> cloned = cashFlowService.cloneRecurringEntries(1L, "2026-12");

        assertThat(cloned).hasSize(1);
        assertThat(cloned.get(0).competence()).isEqualTo("2026-12");
        assertThat(cloned.get(0).status()).isEqualTo(CashFlowEntryStatus.PENDING);

        ArgumentCaptor<CashFlowEntry> captor = ArgumentCaptor.forClass(CashFlowEntry.class);
        verify(cashFlowEntryRepository).save(captor.capture());
        assertThat(captor.getValue().getEntryDate()).isEqualTo(LocalDate.of(2026, 12, 10));
    }

    private List<CashFlowEntryResponseDTO> saveBatch(BigDecimal total, int n, InstallmentInterestMode mode, String rate, CashFlowEntryStatus status) {
        when(cashFlowEntryRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        return cashFlowService.createInstallmentsBatch(1L, new CashFlowInstallmentBatchRequestDTO(
                "Sofa", "Casa", total, n, "2026-01", 31, status, mode, rate == null ? null : new BigDecimal(rate)));
    }

    @Test
    void shouldComputeFreeBalanceAsIncomeMinusExpensesIgnoringInvestments() {
        CashFlowEntry salary = CashFlowEntry.builder()
                .id(1L).competence("2026-12").description("Renda").category("Renda")
                .entryType(CashFlowEntryType.INCOME).amount(new BigDecimal("1500.00"))
                .entryDate(LocalDate.of(2026, 12, 1)).status(CashFlowEntryStatus.PAID).build();
        Transaction buy = Transaction.builder()
                .type(TransactionType.BUY).currency(CurrencyType.BRL)
                .totalAmount(new BigDecimal("400.00"))
                .transactionDate(Instant.parse("2026-12-05T15:00:00Z")).build();
        when(cashFlowEntryRepository.findByUserIdAndCompetenceOrderByEntryDateDescIdDesc(1L, "2026-12")).thenReturn(List.of(salary));
        when(transactionRepository.findByOwnerIdAndTransactionDateRange(eq(1L), any(), any())).thenReturn(List.of(buy));

        CashFlowSummaryDTO s = cashFlowService.getSummary(1L, "2026-12", true);
        assertThat(s.freeBalance()).isEqualByComparingTo("1500.00");
        assertThat(s.balanceAfterInvestments()).isEqualByComparingTo("1100.00");
        assertThat(s.budgetAlert().level()).isEqualTo(BudgetAlertLevel.HEALTHY);
    }

    @Test
    void shouldSplitInstallmentsWithoutInterestAndKeepFirstStatusAndClampDay() {
        List<CashFlowEntryResponseDTO> saved = saveBatch(new BigDecimal("100.00"), 3, InstallmentInterestMode.NONE, "0", CashFlowEntryStatus.PAID);
        assertThat(saved.get(0).amount()).isEqualByComparingTo("33.34");
        assertThat(saved.get(1).amount()).isEqualByComparingTo("33.33");
        assertThat(saved.get(0).status()).isEqualTo(CashFlowEntryStatus.PAID);
        assertThat(saved.get(1).status()).isEqualTo(CashFlowEntryStatus.PENDING);
        assertThat(saved.get(1).entryDate()).isEqualTo(LocalDate.of(2026, 2, 28));
        assertThat(saved.get(0).description()).isEqualTo("Sofa (1/3)");
        assertThat(saved.get(2).description()).isEqualTo("Sofa (3/3)");
    }

    @Test
    void shouldApplyPriceTableForMonthlyCompoundInterest() {
        // PV=1000, i=2%, n=12 -> PMT = 94.56
        List<CashFlowEntryResponseDTO> saved = saveBatch(new BigDecimal("1000.00"), 12, InstallmentInterestMode.MONTHLY_COMPOUND, "2", null);
        assertThat(saved).hasSize(12);
        assertThat(saved).allSatisfy(e -> assertThat(e.amount()).isEqualByComparingTo("94.56"));
    }

    @Test
    void shouldApplyTotalPercentInterestAdjustingCentsOnFirstInstallment() {
        // 100 * 1.10 = 110.00 / 3 -> 36.67 + 36.67 + 36.66 ; ajuste na 1a: 36.66 base 36.67 resto -0.01
        List<CashFlowEntryResponseDTO> saved = saveBatch(new BigDecimal("100.00"), 3, InstallmentInterestMode.TOTAL_PERCENT, "10", null);
        BigDecimal sum = saved.stream().map(CashFlowEntryResponseDTO::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(sum).isEqualByComparingTo("110.00");
    }

    @Test
    void shouldDeleteInstallmentGroupInBatchAndRejectUnknownGroup() {
        when(cashFlowEntryRepository.deleteByUserIdAndInstallmentGroupId(1L, "g-1")).thenReturn(3L);
        assertThat(cashFlowService.deleteInstallmentGroup(1L, "g-1")).isEqualTo(3);
        verify(cashFlowEntryRepository).deleteByUserIdAndInstallmentGroupId(1L, "g-1");

        when(cashFlowEntryRepository.deleteByUserIdAndInstallmentGroupId(1L, "nope")).thenReturn(0L);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> cashFlowService.deleteInstallmentGroup(1L, "nope"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}