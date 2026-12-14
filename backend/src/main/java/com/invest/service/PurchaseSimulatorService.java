package com.invest.service;

import com.invest.domain.enums.BudgetAlertLevel;
import com.invest.domain.enums.CashFlowEntryType;
import com.invest.domain.model.CashFlowEntry;
import com.invest.dto.BudgetAlertDTO;
import com.invest.dto.PurchaseSimulationRequestDTO;
import com.invest.dto.PurchaseSimulationResponseDTO;
import com.invest.dto.PurchaseSimulationResponseDTO.MonthlyCommitmentProjection;
import com.invest.provider.ai.PurchaseAdvisorClient;
import com.invest.provider.ai.PurchaseAdvisorClient.AdvisorAssessment;
import com.invest.provider.ai.PurchaseAdvisorClient.AdvisorInput;
import com.invest.repository.CashFlowEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.*;

@Service
public class PurchaseSimulatorService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO_DISPLAY = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal EXCEEDED_THRESHOLD = new BigDecimal("100.00");

    private final CashFlowEntryRepository cashFlowEntryRepository;
    private final PurchaseAdvisorClient purchaseAdvisorClient;

    public PurchaseSimulatorService(
            CashFlowEntryRepository cashFlowEntryRepository,
            PurchaseAdvisorClient purchaseAdvisorClient) {
        this.cashFlowEntryRepository = cashFlowEntryRepository;
        this.purchaseAdvisorClient = purchaseAdvisorClient;
    }

    @Transactional(readOnly = true)
    public PurchaseSimulationResponseDTO simulatePurchase(Long userId, PurchaseSimulationRequestDTO request) {
        YearMonth startYm = YearMonth.parse(request.startCompetence().trim());
        int installments = request.installments();
        BigDecimal totalAmount = request.totalAmount().setScale(2, RoundingMode.HALF_UP);

        // Passo 1: Cálculo determinístico em BigDecimal com ajuste de centavos na 1ª parcela
        BigDecimal baseInstallment = totalAmount.divide(BigDecimal.valueOf(installments), 2, RoundingMode.HALF_UP);
        BigDecimal remainder = totalAmount.subtract(baseInstallment.multiply(BigDecimal.valueOf(installments)));
        BigDecimal firstInstallment = baseInstallment.add(remainder).setScale(2, RoundingMode.HALF_UP);

        List<String> targetCompetences = new ArrayList<>(installments);
        for (int i = 0; i < installments; i++) {
            targetCompetences.add(startYm.plusMonths(i).toString());
        }

        List<CashFlowEntry> entriesInWindow = cashFlowEntryRepository
                .findByUserIdAndCompetenceInOrderByCompetenceAscEntryDateAsc(userId, targetCompetences);
        Map<String, List<CashFlowEntry>> entriesByComp = new HashMap<>();
        for (CashFlowEntry entry : entriesInWindow) {
            entriesByComp.computeIfAbsent(entry.getCompetence(), k -> new ArrayList<>()).add(entry);
        }

        // Base do mês inicial para projetar renda e recorrências ativas nos meses futuros ainda não clonados
        List<CashFlowEntry> startEntries = entriesByComp.getOrDefault(startYm.toString(), List.of());
        BigDecimal baselineIncome = sumByType(startEntries, CashFlowEntryType.INCOME);
        BigDecimal activeRecurringExpenses = startEntries.stream()
                .filter(e -> e.getEntryType() != CashFlowEntryType.INCOME)
                .filter(e -> Boolean.TRUE.equals(e.getRecurring()) && Boolean.TRUE.equals(e.getActiveRecurrence()))
                .map(CashFlowEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        List<MonthlyCommitmentProjection> projections = new ArrayList<>(installments);
        BigDecimal currentFreeBalance = ZERO_DISPLAY;
        BigDecimal firstMonthProjectedFree = ZERO_DISPLAY;
        BigDecimal firstMonthProjectedCommit = ZERO_DISPLAY;
        BudgetAlertLevel firstMonthAlert = BudgetAlertLevel.HEALTHY;

        for (int i = 0; i < installments; i++) {
            String comp = targetCompetences.get(i);
            List<CashFlowEntry> monthEntries = entriesByComp.getOrDefault(comp, List.of());
            BigDecimal monthIncome = sumByType(monthEntries, CashFlowEntryType.INCOME);
            BigDecimal estimatedIncome = monthIncome.compareTo(BigDecimal.ZERO) > 0 ? monthIncome : baselineIncome;

            BigDecimal existingExpenses = sumExpenses(monthEntries);
            // Para meses futuros sem recorrências clonadas ainda, projeta recorrências ativas + parcelas já lançadas
            if (i > 0) {
                boolean hasRecurringAlready = monthEntries.stream()
                        .anyMatch(e -> e.getEntryType() != CashFlowEntryType.INCOME && Boolean.TRUE.equals(e.getRecurring()));
                if (!hasRecurringAlready) {
                    existingExpenses = existingExpenses.add(activeRecurringExpenses).setScale(2, RoundingMode.HALF_UP);
                }
            }

            BigDecimal installmentForMonth = (i == 0 ? firstInstallment : baseInstallment);
            BigDecimal projectedTotalExpenses = existingExpenses.add(installmentForMonth).setScale(2, RoundingMode.HALF_UP);
            BigDecimal projectedFree = estimatedIncome.subtract(projectedTotalExpenses).setScale(2, RoundingMode.HALF_UP);

            BigDecimal projectedCommitPct;
            if (estimatedIncome.compareTo(BigDecimal.ZERO) <= 0) {
                projectedCommitPct = projectedTotalExpenses.compareTo(BigDecimal.ZERO) > 0
                        ? EXCEEDED_THRESHOLD
                        : ZERO_DISPLAY;
            } else {
                projectedCommitPct = projectedTotalExpenses.multiply(HUNDRED)
                        .divide(estimatedIncome, 2, RoundingMode.HALF_UP);
            }

            BudgetAlertDTO alert = CashFlowService.buildBudgetAlert(projectedCommitPct);
            projections.add(new MonthlyCommitmentProjection(
                    comp,
                    estimatedIncome,
                    existingExpenses,
                    installmentForMonth,
                    projectedTotalExpenses,
                    projectedCommitPct,
                    projectedFree,
                    alert.level()
            ));

            if (i == 0) {
                currentFreeBalance = estimatedIncome.subtract(existingExpenses).setScale(2, RoundingMode.HALF_UP);
                firstMonthProjectedFree = projectedFree;
                firstMonthProjectedCommit = projectedCommitPct;
                firstMonthAlert = alert.level();
            }
        }

        BigDecimal incomeImpactPercent = baselineIncome.compareTo(BigDecimal.ZERO) > 0
                ? firstInstallment.multiply(HUNDRED).divide(baselineIncome, 2, RoundingMode.HALF_UP)
                : EXCEEDED_THRESHOLD;

        // Passo 2: Julgamento qualitativo via API OpenAI-compatible (com fallback determinístico)
        AdvisorAssessment assessment = purchaseAdvisorClient.evaluatePurchase(new AdvisorInput(
                request.itemName().trim(),
                request.reason().trim(),
                totalAmount,
                installments,
                firstInstallment,
                incomeImpactPercent,
                firstMonthProjectedCommit,
                firstMonthProjectedFree,
                firstMonthAlert
        ));

        return new PurchaseSimulationResponseDTO(
                request.itemName().trim(),
                totalAmount,
                installments,
                baseInstallment,
                firstInstallment,
                incomeImpactPercent,
                currentFreeBalance,
                firstMonthProjectedFree,
                firstMonthProjectedCommit,
                firstMonthAlert,
                projections,
                assessment.irresponsibilityIndex(),
                assessment.verdict(),
                assessment.analysis(),
                assessment.practicalAdvice(),
                assessment.aiPowered()
        );
    }

    private BigDecimal sumByType(List<CashFlowEntry> entries, CashFlowEntryType type) {
        return entries.stream()
                .filter(e -> e.getEntryType() == type)
                .map(CashFlowEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal sumExpenses(List<CashFlowEntry> entries) {
        return entries.stream()
                .filter(e -> e.getEntryType() != CashFlowEntryType.INCOME)
                .map(CashFlowEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
