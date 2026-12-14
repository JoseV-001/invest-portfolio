package com.invest.service;

import com.invest.domain.enums.BudgetAlertLevel;
import com.invest.domain.enums.CashFlowEntryStatus;
import com.invest.domain.enums.CashFlowEntryType;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.InstallmentInterestMode;
import com.invest.domain.enums.TransactionType;
import com.invest.domain.model.CashFlowEntry;
import com.invest.domain.model.Transaction;
import com.invest.domain.model.User;
import com.invest.dto.BudgetAlertDTO;
import com.invest.dto.CashFlowCategoryShareDTO;
import com.invest.dto.CashFlowEntryRequestDTO;
import com.invest.dto.CashFlowEntryResponseDTO;
import com.invest.dto.CashFlowHistoryResponseDTO;
import com.invest.dto.CashFlowHistoryResponseDTO.CashFlowHistoryPointDTO;
import com.invest.dto.CashFlowInstallmentBatchRequestDTO;
import com.invest.dto.CashFlowSummaryDTO;
import com.invest.repository.CashFlowEntryRepository;
import com.invest.repository.TransactionRepository;
import com.invest.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class CashFlowService {

    private static final ZoneId BRT = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter MONTH_LABEL_FMT = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO_DISPLAY = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal WARNING_THRESHOLD = new BigDecimal("70.00");
    private static final BigDecimal CRITICAL_THRESHOLD = new BigDecimal("90.00");
    private static final BigDecimal EXCEEDED_THRESHOLD = new BigDecimal("100.00");

    private static final List<CashFlowEntryType> RECURRING_EXPENSE_TYPES = List.of(
            CashFlowEntryType.FIXED_EXPENSE,
            CashFlowEntryType.SUBSCRIPTION
    );

    private final CashFlowEntryRepository cashFlowEntryRepository;
    private final TransactionRepository transactionRepository;
    private final CurrencyService currencyService;
    private final UserRepository userRepository;
    private AuditLogService auditLogService;

    @Autowired(required = false)
    public void setAuditLogService(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    public CashFlowService(
            CashFlowEntryRepository cashFlowEntryRepository,
            TransactionRepository transactionRepository,
            CurrencyService currencyService,
            UserRepository userRepository) {
        this.cashFlowEntryRepository = cashFlowEntryRepository;
        this.transactionRepository = transactionRepository;
        this.currencyService = currencyService;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<CashFlowEntryResponseDTO> listByCompetence(Long userId, String competence) {
        String normalized = normalizeCompetence(competence);
        return cashFlowEntryRepository.findByUserIdAndCompetenceOrderByEntryDateDescIdDesc(userId, normalized)
                .stream()
                .map(this::mapToDTO)
                .toList();
    }

    @Transactional
    @CacheEvict(value = {"cash_flow_summary", "cash_flow_history", "dividends_summary"}, allEntries = true)
    public CashFlowEntryResponseDTO createEntry(Long userId, CashFlowEntryRequestDTO request) {
        User owner = userRepository.getReferenceById(userId);
        String normalizedCompetence = normalizeCompetence(request.competence());
        boolean recurring = Boolean.TRUE.equals(request.recurring());
        boolean activeRecurrence = recurring && (request.activeRecurrence() == null || request.activeRecurrence());

        CashFlowEntry entry = CashFlowEntry.builder()
                .user(owner)
                .competence(normalizedCompetence)
                .description(request.description().trim())
                .category(request.category().trim())
                .entryType(request.entryType())
                .amount(request.amount().setScale(FinancialMathEngine.MONEY_SCALE, RoundingMode.HALF_UP))
                .entryDate(request.entryDate())
                .dueDay(request.dueDay() != null ? request.dueDay() : request.entryDate().getDayOfMonth())
                .status(request.status() != null ? request.status() : CashFlowEntryStatus.PENDING)
                .recurring(recurring)
                .activeRecurrence(activeRecurrence)
                .installmentGroupId(request.installmentGroupId())
                .installmentNumber(request.installmentNumber())
                .totalInstallments(request.totalInstallments())
                .build();

        CashFlowEntry saved = cashFlowEntryRepository.save(entry);
        if (auditLogService != null) {
            auditLogService.recordForCurrentUser(userId, "CASHFLOW_CREATE",
                    String.format("%s | %s | R$ %s (%s)", saved.getEntryType(), saved.getDescription(),
                            saved.getAmount().setScale(2, RoundingMode.HALF_UP), saved.getCompetence()));
        }
        return mapToDTO(saved);
    }

    @Transactional
    @CacheEvict(value = {"cash_flow_summary", "cash_flow_history", "dividends_summary"}, allEntries = true)
    public CashFlowEntryResponseDTO updateEntry(Long userId, Long id, CashFlowEntryRequestDTO request) {
        CashFlowEntry existing = cashFlowEntryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Lançamento de fluxo não encontrado: " + id));
        if (existing.getUser() == null || !existing.getUser().getId().equals(userId)) {
            throw new SecurityException("Acesso negado a este lançamento.");
        }

        boolean recurring = Boolean.TRUE.equals(request.recurring());
        boolean activeRecurrence = recurring && (request.activeRecurrence() == null || request.activeRecurrence());

        existing.setCompetence(normalizeCompetence(request.competence()));
        existing.setDescription(request.description().trim());
        existing.setCategory(request.category().trim());
        existing.setEntryType(request.entryType());
        existing.setAmount(request.amount().setScale(FinancialMathEngine.MONEY_SCALE, RoundingMode.HALF_UP));
        existing.setEntryDate(request.entryDate());
        existing.setDueDay(request.dueDay() != null ? request.dueDay() : request.entryDate().getDayOfMonth());
        if (request.status() != null) {
            existing.setStatus(request.status());
        }
        existing.setRecurring(recurring);
        existing.setActiveRecurrence(activeRecurrence);
        existing.setInstallmentGroupId(request.installmentGroupId());
        existing.setInstallmentNumber(request.installmentNumber());
        existing.setTotalInstallments(request.totalInstallments());

        CashFlowEntry saved = cashFlowEntryRepository.save(existing);
        if (auditLogService != null) {
            auditLogService.recordForCurrentUser(userId, "CASHFLOW_UPDATE",
                    String.format("%s | %s | R$ %s (%s)", saved.getEntryType(), saved.getDescription(),
                            saved.getAmount().setScale(2, RoundingMode.HALF_UP), saved.getCompetence()));
        }
        return mapToDTO(saved);
    }

    @Transactional
    @CacheEvict(value = {"cash_flow_summary", "cash_flow_history", "dividends_summary"}, allEntries = true)
    public void deleteEntry(Long userId, Long id) {
        CashFlowEntry existing = cashFlowEntryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Lançamento de fluxo não encontrado: " + id));
        if (existing.getUser() == null || !existing.getUser().getId().equals(userId)) {
            throw new SecurityException("Acesso negado a este lançamento.");
        }
        cashFlowEntryRepository.deleteById(id);
        if (auditLogService != null) {
            auditLogService.recordForCurrentUser(userId, "CASHFLOW_DELETE",
                    String.format("%s | %s | R$ %s (%s)", existing.getEntryType(), existing.getDescription(),
                            existing.getAmount().setScale(2, RoundingMode.HALF_UP), existing.getCompetence()));
        }
    }

    /**
     * Grava atomicamente N parcelas em competências consecutivas compartilhando o mesmo installmentGroupId.
     * Eventual diferença de centavos de arredondamento é somada na 1ª parcela para fechar exatamente totalAmount.
     */
    @Transactional
    @CacheEvict(value = {"cash_flow_summary", "cash_flow_history", "dividends_summary"}, allEntries = true)
    public List<CashFlowEntryResponseDTO> createInstallmentsBatch(Long userId, CashFlowInstallmentBatchRequestDTO request) {
        User owner = userRepository.getReferenceById(userId);
        YearMonth startYm = parseCompetence(request.startCompetence());
        int totalInstallments = request.installments();
        BigDecimal[] amounts = calculateInstallmentAmounts(
                request.totalAmount(), totalInstallments, request.interestMode(), request.interestRate());
        BigDecimal baseInstallment = amounts[0];
        BigDecimal firstInstallment = amounts[1];
        CashFlowEntryStatus firstStatus = request.status() != null ? request.status() : CashFlowEntryStatus.PENDING;

        String groupId = UUID.randomUUID().toString();
        int targetDay = request.dueDay() != null ? request.dueDay() : LocalDate.now(BRT).getDayOfMonth();
        String baseDesc = request.description().trim();
        String category = request.category().trim();

        List<CashFlowEntry> toSave = new ArrayList<>(totalInstallments);
        for (int i = 0; i < totalInstallments; i++) {
            YearMonth ym = startYm.plusMonths(i);
            int installmentNumber = i + 1;
            BigDecimal amount = (installmentNumber == 1 ? firstInstallment : baseInstallment)
                    .setScale(FinancialMathEngine.MONEY_SCALE, RoundingMode.HALF_UP);
            int clampedDay = Math.min(targetDay, ym.lengthOfMonth());
            String labelDesc = totalInstallments > 1
                    ? String.format("%s (%d/%d)", baseDesc, installmentNumber, totalInstallments)
                    : baseDesc;

            toSave.add(CashFlowEntry.builder()
                    .user(owner)
                    .competence(ym.toString())
                    .description(labelDesc.length() > 160 ? labelDesc.substring(0, 160) : labelDesc)
                    .category(category)
                    .entryType(CashFlowEntryType.VARIABLE_EXPENSE)
                    .amount(amount)
                    .entryDate(ym.atDay(clampedDay))
                    .dueDay(clampedDay)
                    .status(installmentNumber == 1 ? firstStatus : CashFlowEntryStatus.PENDING)
                    .recurring(false)
                    .activeRecurrence(false)
                    .installmentGroupId(groupId)
                    .installmentNumber(installmentNumber)
                    .totalInstallments(totalInstallments)
                    .build());
        }

        List<CashFlowEntry> saved = cashFlowEntryRepository.saveAll(toSave);
        if (auditLogService != null && !saved.isEmpty()) {
            auditLogService.recordForCurrentUser(userId, "CASHFLOW_CREATE",
                    String.format("Parcelamento %dx | %s | Total %s (%s)", totalInstallments, baseDesc,
                            request.totalAmount().setScale(2, RoundingMode.HALF_UP), startYm));
        }
        return saved.stream().map(this::mapToDTO).toList();
    }

    /**
     * Retorna [parcelaBase, primeiraParcela]. Juros: NONE/0 divide o total; MONTHLY_COMPOUND usa Tabela Price
     * (PMT arredondado a 2 casas, todas as parcelas iguais); TOTAL_PERCENT aplica acréscimo sobre o total.
     */
    static BigDecimal[] calculateInstallmentAmounts(
            BigDecimal rawTotal, int n, InstallmentInterestMode mode, BigDecimal rate) {
        MathContext mc = MathContext.DECIMAL128;
        BigDecimal total = rawTotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal safeRate = rate != null ? rate : BigDecimal.ZERO;
        InstallmentInterestMode safeMode = mode != null ? mode : InstallmentInterestMode.NONE;
        BigDecimal bigN = BigDecimal.valueOf(n);

        if (safeMode == InstallmentInterestMode.MONTHLY_COMPOUND && safeRate.signum() > 0) {
            BigDecimal i = safeRate.divide(HUNDRED, mc);
            BigDecimal factor = BigDecimal.ONE.add(i).pow(n, mc);
            BigDecimal pmt = total.multiply(i.multiply(factor, mc), mc)
                    .divide(factor.subtract(BigDecimal.ONE), mc)
                    .setScale(2, RoundingMode.HALF_UP);
            return new BigDecimal[]{pmt, pmt};
        }

        if (safeMode == InstallmentInterestMode.TOTAL_PERCENT && safeRate.signum() > 0) {
            total = total.multiply(BigDecimal.ONE.add(safeRate.divide(HUNDRED, mc)), mc)
                    .setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal base = total.divide(bigN, 2, RoundingMode.HALF_UP);
        BigDecimal remainder = total.subtract(base.multiply(bigN));
        return new BigDecimal[]{base, base.add(remainder).setScale(2, RoundingMode.HALF_UP)};
    }

    @Transactional
    @CacheEvict(value = {"cash_flow_summary", "cash_flow_history", "dividends_summary"}, allEntries = true)
    public int deleteInstallmentGroup(Long userId, String groupId) {
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("Grupo de parcelas inválido.");
        }
        long deleted = cashFlowEntryRepository.deleteByUserIdAndInstallmentGroupId(userId, groupId.trim());
        if (deleted == 0) {
            throw new IllegalArgumentException("Parcelamento não encontrado: " + groupId);
        }
        if (auditLogService != null) {
            auditLogService.recordForCurrentUser(userId, "CASHFLOW_DELETE",
                    String.format("Parcelamento excluído em lote (%d parcelas, grupo %s)", deleted, groupId));
        }
        return (int) deleted;
    }

    /**
     * Clona de forma idempotente despesas fixas e assinaturas ativas do mês anterior para targetCompetence.
     */
    @Transactional
    @CacheEvict(value = {"cash_flow_summary", "cash_flow_history", "dividends_summary"}, allEntries = true)
    public List<CashFlowEntryResponseDTO> cloneRecurringEntries(Long userId, String targetCompetence) {
        User owner = userRepository.getReferenceById(userId);
        YearMonth targetYm = parseCompetence(targetCompetence);
        YearMonth previousYm = targetYm.minusMonths(1);

        List<CashFlowEntry> previousRecurring = cashFlowEntryRepository
                .findByUserIdAndCompetenceAndRecurringTrueAndActiveRecurrenceTrueAndEntryTypeIn(
                        userId, previousYm.toString(), RECURRING_EXPENSE_TYPES);

        List<CashFlowEntry> created = new ArrayList<>();
        for (CashFlowEntry source : previousRecurring) {
            boolean alreadyExists = cashFlowEntryRepository.existsByUserIdAndCompetenceAndDescriptionIgnoreCaseAndEntryTypeAndAmount(
                    userId, targetYm.toString(), source.getDescription(), source.getEntryType(), source.getAmount());
            if (alreadyExists) {
                continue;
            }

            int day = source.getDueDay() != null ? source.getDueDay() : source.getEntryDate().getDayOfMonth();
            int clampedDay = Math.min(Math.max(1, day), targetYm.lengthOfMonth());

            CashFlowEntry clone = CashFlowEntry.builder()
                    .user(owner)
                    .competence(targetYm.toString())
                    .description(source.getDescription())
                    .category(source.getCategory())
                    .entryType(source.getEntryType())
                    .amount(source.getAmount())
                    .entryDate(targetYm.atDay(clampedDay))
                    .dueDay(day)
                    .status(CashFlowEntryStatus.PENDING)
                    .recurring(true)
                    .activeRecurrence(true)
                    .build();
            created.add(cashFlowEntryRepository.save(clone));
        }

        return created.stream().map(this::mapToDTO).toList();
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "cash_flow_summary", key = "#userId + '_' + #competence + '_' + #includePortfolio")
    public CashFlowSummaryDTO getSummary(Long userId, String competence, boolean includePortfolio) {
        YearMonth ym = parseCompetence(competence);
        return computeSummaryInternal(userId, ym, includePortfolio);
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "cash_flow_history", key = "#userId + '_' + #months + '_' + #referenceCompetence")
    public CashFlowHistoryResponseDTO getHistory(Long userId, int months, String referenceCompetence) {
        int safeMonths = Math.max(1, Math.min(24, months));
        YearMonth refYm = parseCompetence(referenceCompetence);

        List<YearMonth> window = new ArrayList<>(safeMonths);
        for (int i = safeMonths - 1; i >= 0; i--) {
            window.add(refYm.minusMonths(i));
        }

        List<String> competences = window.stream().map(YearMonth::toString).toList();
        List<CashFlowEntry> allEntries = cashFlowEntryRepository.findByUserIdAndCompetenceInOrderByCompetenceAscEntryDateAsc(userId, competences);

        Map<String, List<CashFlowEntry>> entriesByComp = new HashMap<>();
        for (CashFlowEntry entry : allEntries) {
            entriesByComp.computeIfAbsent(entry.getCompetence(), k -> new ArrayList<>()).add(entry);
        }

        Instant rangeStart = window.get(0).atDay(1).atStartOfDay(BRT).toInstant();
        Instant rangeEnd = refYm.plusMonths(1).atDay(1).atStartOfDay(BRT).toInstant();
        Map<String, BigDecimal> investedByComp = computeInvestedByCompetence(userId, rangeStart, rangeEnd);

        List<CashFlowHistoryPointDTO> points = new ArrayList<>(safeMonths);
        for (YearMonth ym : window) {
            String key = ym.toString();
            List<CashFlowEntry> monthEntries = entriesByComp.getOrDefault(key, List.of());
            BigDecimal income = sumByType(monthEntries, CashFlowEntryType.INCOME);
            BigDecimal expenses = sumExpenses(monthEntries);
            BigDecimal invested = investedByComp.getOrDefault(key, ZERO_DISPLAY);
            BigDecimal freeBalance = income.subtract(expenses).setScale(2, RoundingMode.HALF_UP);

            points.add(new CashFlowHistoryPointDTO(
                    key,
                    ym.format(MONTH_LABEL_FMT),
                    income,
                    expenses,
                    invested,
                    freeBalance
            ));
        }

        List<CashFlowEntry> refEntries = entriesByComp.getOrDefault(refYm.toString(), List.of());
        BigDecimal refExpenses = sumExpenses(refEntries);
        List<CashFlowCategoryShareDTO> categoryDistribution = buildCategoryBreakdown(refEntries, refExpenses);

        BigDecimal expensesMoM = ZERO_DISPLAY;
        BigDecimal investedMoM = ZERO_DISPLAY;
        if (points.size() >= 2) {
            CashFlowHistoryPointDTO prev = points.get(points.size() - 2);
            CashFlowHistoryPointDTO curr = points.get(points.size() - 1);
            expensesMoM = calculateMoMPercent(prev.totalExpenses(), curr.totalExpenses());
            investedMoM = calculateMoMPercent(prev.totalInvested(), curr.totalInvested());
        }

        return new CashFlowHistoryResponseDTO(
                refYm.toString(),
                expensesMoM,
                investedMoM,
                categoryDistribution,
                points
        );
    }

    /**
     * Helper interno chamado diretamente sem self-invocation de @Cacheable.
     */
    private CashFlowSummaryDTO computeSummaryInternal(Long userId, YearMonth ym, boolean includePortfolio) {
        String comp = ym.toString();
        List<CashFlowEntry> entries = cashFlowEntryRepository.findByUserIdAndCompetenceOrderByEntryDateDescIdDesc(userId, comp);

        BigDecimal totalIncome = sumByType(entries, CashFlowEntryType.INCOME);
        BigDecimal fixedExpenses = sumByType(entries, CashFlowEntryType.FIXED_EXPENSE);
        BigDecimal subscriptionsTotal = sumByType(entries, CashFlowEntryType.SUBSCRIPTION);
        BigDecimal variableExpenses = sumByType(entries, CashFlowEntryType.VARIABLE_EXPENSE);
        BigDecimal totalExpenses = fixedExpenses.add(subscriptionsTotal).add(variableExpenses)
                .setScale(2, RoundingMode.HALF_UP);

        Instant monthStart = ym.atDay(1).atStartOfDay(BRT).toInstant();
        Instant monthEnd = ym.plusMonths(1).atDay(1).atStartOfDay(BRT).toInstant();
        BigDecimal totalInvested = includePortfolio
                ? computeInvestedByCompetence(userId, monthStart, monthEnd).getOrDefault(comp, ZERO_DISPLAY)
                : ZERO_DISPLAY;

        BigDecimal freeBalance = totalIncome.subtract(totalExpenses).setScale(2, RoundingMode.HALF_UP);
        BigDecimal balanceAfterInvestments = freeBalance.subtract(totalInvested).setScale(2, RoundingMode.HALF_UP);

        BigDecimal commitmentPercent;
        BigDecimal savingsRatePercent;
        if (totalIncome.compareTo(BigDecimal.ZERO) <= 0) {
            commitmentPercent = totalExpenses.compareTo(BigDecimal.ZERO) > 0
                    ? EXCEEDED_THRESHOLD
                    : ZERO_DISPLAY;
            savingsRatePercent = ZERO_DISPLAY;
        } else {
            commitmentPercent = totalExpenses.multiply(HUNDRED)
                    .divide(totalIncome, 2, RoundingMode.HALF_UP);
            BigDecimal savedAndFree = totalInvested.add(balanceAfterInvestments.max(BigDecimal.ZERO));
            savingsRatePercent = savedAndFree.multiply(HUNDRED)
                    .divide(totalIncome, 2, RoundingMode.HALF_UP);
        }

        BudgetAlertDTO budgetAlert = buildBudgetAlert(commitmentPercent);
        List<CashFlowCategoryShareDTO> categoryBreakdown = buildCategoryBreakdown(entries, totalExpenses);
        List<CashFlowEntryResponseDTO> entryDTOs = entries.stream().map(this::mapToDTO).toList();

        return new CashFlowSummaryDTO(
                comp,
                totalIncome,
                fixedExpenses,
                subscriptionsTotal,
                variableExpenses,
                totalExpenses,
                totalInvested,
                freeBalance,
                balanceAfterInvestments,
                savingsRatePercent,
                commitmentPercent,
                budgetAlert,
                categoryBreakdown,
                entryDTOs
        );
    }

    public static BudgetAlertDTO buildBudgetAlert(BigDecimal commitmentPercent) {
        BigDecimal safe = commitmentPercent != null
                ? commitmentPercent.setScale(2, RoundingMode.HALF_UP)
                : ZERO_DISPLAY;

        if (safe.compareTo(EXCEEDED_THRESHOLD) >= 0) {
            return new BudgetAlertDTO(
                    BudgetAlertLevel.EXCEEDED,
                    "Orçamento estourado: gastos superaram a renda mensal.",
                    safe
            );
        }
        if (safe.compareTo(CRITICAL_THRESHOLD) >= 0) {
            return new BudgetAlertDTO(
                    BudgetAlertLevel.CRITICAL,
                    "Alerta crítico: margem livre quase zerada neste mês.",
                    safe
            );
        }
        if (safe.compareTo(WARNING_THRESHOLD) >= 0) {
            return new BudgetAlertDTO(
                    BudgetAlertLevel.WARNING,
                    String.format("Segura as pontas com gasto esse mês: você já comprometeu %s%% da renda.", safe.toPlainString()),
                    safe
            );
        }
        return new BudgetAlertDTO(
                BudgetAlertLevel.HEALTHY,
                "Fluxo saudável: margem livre preservada para aportes.",
                safe
        );
    }

    private Map<String, BigDecimal> computeInvestedByCompetence(Long userId, Instant startInclusive, Instant endExclusive) {
        List<Transaction> txs = transactionRepository.findByOwnerIdAndTransactionDateRange(userId, startInclusive, endExclusive);
        List<Transaction> buys = txs.stream()
                .filter(tx -> tx.getType() == TransactionType.BUY)
                .toList();
        if (buys.isEmpty()) {
            return Map.of();
        }

        BigDecimal fallbackUsdRate = null;
        Map<String, BigDecimal> totals = new HashMap<>();

        for (Transaction tx : buys) {
            if (tx.getTransactionDate() == null || tx.getTotalAmount() == null) {
                continue;
            }
            String comp = YearMonth.from(tx.getTransactionDate().atZone(BRT)).toString();
            BigDecimal amountBrl;
            if (tx.getCurrency() == CurrencyType.USD) {
                BigDecimal fx = tx.getExchangeRateOnDate();
                if (fx == null || fx.compareTo(BigDecimal.ZERO) <= 0) {
                    if (fallbackUsdRate == null) {
                        fallbackUsdRate = currencyService.getUsdToBrlRate();
                    }
                    fx = fallbackUsdRate;
                }
                amountBrl = FinancialMathEngine.convertUsdToBrl(tx.getTotalAmount(), fx);
            } else {
                amountBrl = tx.getTotalAmount();
            }
            totals.merge(comp, amountBrl, BigDecimal::add);
        }

        Map<String, BigDecimal> rounded = new HashMap<>();
        totals.forEach((k, v) -> rounded.put(k, v.setScale(2, RoundingMode.HALF_UP)));
        return rounded;
    }

    private List<CashFlowCategoryShareDTO> buildCategoryBreakdown(List<CashFlowEntry> entries, BigDecimal totalExpenses) {
        if (totalExpenses.compareTo(BigDecimal.ZERO) <= 0) {
            return List.of();
        }
        Map<String, BigDecimal> byCategory = new LinkedHashMap<>();
        for (CashFlowEntry entry : entries) {
            if (entry.getEntryType() == CashFlowEntryType.INCOME) {
                continue;
            }
            byCategory.merge(entry.getCategory(), entry.getAmount(), BigDecimal::add);
        }

        return byCategory.entrySet().stream()
                .map(e -> {
                    BigDecimal amt = e.getValue().setScale(2, RoundingMode.HALF_UP);
                    BigDecimal pct = amt.multiply(HUNDRED).divide(totalExpenses, 2, RoundingMode.HALF_UP);
                    return new CashFlowCategoryShareDTO(e.getKey(), amt, pct);
                })
                .sorted(Comparator.comparing(CashFlowCategoryShareDTO::totalAmount).reversed())
                .toList();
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

    private BigDecimal calculateMoMPercent(BigDecimal previous, BigDecimal current) {
        if (previous == null || previous.compareTo(BigDecimal.ZERO) <= 0) {
            return current != null && current.compareTo(BigDecimal.ZERO) > 0
                    ? EXCEEDED_THRESHOLD
                    : ZERO_DISPLAY;
        }
        return current.subtract(previous)
                .multiply(HUNDRED)
                .divide(previous, 2, RoundingMode.HALF_UP);
    }

    private String normalizeCompetence(String raw) {
        return parseCompetence(raw).toString();
    }

    private YearMonth parseCompetence(String raw) {
        if (raw == null || raw.isBlank()) {
            return YearMonth.now(BRT);
        }
        try {
            return YearMonth.parse(raw.trim());
        } catch (Exception ex) {
            throw new IllegalArgumentException("Competência inválida. Use o formato YYYY-MM.");
        }
    }

    private CashFlowEntryResponseDTO mapToDTO(CashFlowEntry entry) {
        return new CashFlowEntryResponseDTO(
                entry.getId(),
                entry.getCompetence(),
                entry.getDescription(),
                entry.getCategory(),
                entry.getEntryType(),
                entry.getAmount().setScale(2, RoundingMode.HALF_UP),
                entry.getEntryDate(),
                entry.getDueDay(),
                entry.getStatus(),
                Boolean.TRUE.equals(entry.getRecurring()),
                Boolean.TRUE.equals(entry.getActiveRecurrence()),
                entry.getInstallmentGroupId(),
                entry.getInstallmentNumber(),
                entry.getTotalInstallments(),
                entry.getCreatedAt(),
                entry.getUpdatedAt()
        );
    }
}
