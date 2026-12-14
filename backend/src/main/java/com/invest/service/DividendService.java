package com.invest.service;

import com.invest.domain.enums.CashFlowEntryType;
import com.invest.domain.enums.CurrencyType;
import com.invest.domain.enums.DividendStatus;
import com.invest.domain.model.CashFlowEntry;
import com.invest.domain.model.DividendEntry;
import com.invest.domain.model.User;
import com.invest.dto.DividendEntryRequestDTO;
import com.invest.dto.DividendEntryResponseDTO;
import com.invest.dto.DividendsOverviewDTO;
import com.invest.dto.PortfolioSummaryDTO;
import com.invest.dto.SubscriptionCoverageDTO;
import com.invest.repository.CashFlowEntryRepository;
import com.invest.repository.DividendEntryRepository;
import com.invest.repository.UserRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Service
public class DividendService {

    private static final ZoneId BRT = ZoneId.of("America/Sao_Paulo");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO_DISPLAY = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal TWELVE = new BigDecimal("12");

    private final DividendEntryRepository dividendEntryRepository;
    private final CurrencyService currencyService;
    private final PortfolioService portfolioService;
    private final CashFlowEntryRepository cashFlowEntryRepository;
    private final UserRepository userRepository;

    public DividendService(
            DividendEntryRepository dividendEntryRepository,
            CurrencyService currencyService,
            PortfolioService portfolioService,
            CashFlowEntryRepository cashFlowEntryRepository,
            UserRepository userRepository) {
        this.dividendEntryRepository = dividendEntryRepository;
        this.currencyService = currencyService;
        this.portfolioService = portfolioService;
        this.cashFlowEntryRepository = cashFlowEntryRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<DividendEntryResponseDTO> listEntries(Long userId, String competence) {
        if (competence == null || competence.isBlank()) {
            return dividendEntryRepository.findByUserIdOrderByPaymentDateDescIdDesc(userId)
                    .stream()
                    .map(this::mapToDTO)
                    .toList();
        }
        String normalized = parseCompetence(competence).toString();
        return dividendEntryRepository.findByUserIdAndCompetenceOrderByPaymentDateDescIdDesc(userId, normalized)
                .stream()
                .map(this::mapToDTO)
                .toList();
    }

    @Transactional
    @CacheEvict(value = "dividends_summary", allEntries = true)
    public DividendEntryResponseDTO createEntry(Long userId, DividendEntryRequestDTO request) {
        User owner = userRepository.getReferenceById(userId);
        BigDecimal original = request.originalAmount().setScale(FinancialMathEngine.MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal amountBrl = convertToBrl(original, request.currency());
        String competence = YearMonth.from(request.paymentDate()).toString();

        DividendEntry entry = DividendEntry.builder()
                .user(owner)
                .ticker(request.ticker().trim().toUpperCase())
                .assetClass(request.assetClass())
                .dividendType(request.dividendType())
                .originalAmount(original)
                .amountBrl(amountBrl)
                .currency(request.currency())
                .paymentDate(request.paymentDate())
                .competence(competence)
                .status(request.status() != null ? request.status() : DividendStatus.RECEIVED)
                .build();

        return mapToDTO(dividendEntryRepository.save(entry));
    }

    @Transactional
    @CacheEvict(value = "dividends_summary", allEntries = true)
    public DividendEntryResponseDTO updateEntry(Long userId, Long id, DividendEntryRequestDTO request) {
        DividendEntry existing = dividendEntryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Provento não encontrado: " + id));
        if (existing.getUser() == null || !existing.getUser().getId().equals(userId)) {
            throw new SecurityException("Acesso negado a este provento.");
        }

        BigDecimal original = request.originalAmount().setScale(FinancialMathEngine.MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal amountBrl = convertToBrl(original, request.currency());

        existing.setTicker(request.ticker().trim().toUpperCase());
        existing.setAssetClass(request.assetClass());
        existing.setDividendType(request.dividendType());
        existing.setOriginalAmount(original);
        existing.setAmountBrl(amountBrl);
        existing.setCurrency(request.currency());
        existing.setPaymentDate(request.paymentDate());
        existing.setCompetence(YearMonth.from(request.paymentDate()).toString());
        if (request.status() != null) {
            existing.setStatus(request.status());
        }

        return mapToDTO(dividendEntryRepository.save(existing));
    }

    @Transactional
    @CacheEvict(value = "dividends_summary", allEntries = true)
    public void deleteEntry(Long userId, Long id) {
        DividendEntry existing = dividendEntryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Provento não encontrado: " + id));
        if (existing.getUser() == null || !existing.getUser().getId().equals(userId)) {
            throw new SecurityException("Acesso negado a este provento.");
        }
        dividendEntryRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "dividends_summary", key = "#userId + '_' + #competence")
    public DividendsOverviewDTO getSummary(Long userId, String competence) {
        YearMonth refYm = parseCompetence(competence);
        String refComp = refYm.toString();

        List<String> last12Competences = new ArrayList<>(12);
        for (int i = 11; i >= 0; i--) {
            last12Competences.add(refYm.minusMonths(i).toString());
        }

        List<DividendEntry> last12Entries = dividendEntryRepository
                .findByUserIdAndCompetenceInOrderByPaymentDateDescIdDesc(userId, last12Competences);
        List<DividendEntry> monthEntries = last12Entries.stream()
                .filter(e -> refComp.equals(e.getCompetence()))
                .toList();

        BigDecimal receivedMonthBrl = monthEntries.stream()
                .filter(e -> e.getStatus() == DividendStatus.RECEIVED)
                .map(DividendEntry::getAmountBrl)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal provisionedMonthBrl = monthEntries.stream()
                .filter(e -> e.getStatus() == DividendStatus.PROVISIONED)
                .map(DividendEntry::getAmountBrl)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal last12MonthsBrl = last12Entries.stream()
                .filter(e -> e.getStatus() == DividendStatus.RECEIVED)
                .map(DividendEntry::getAmountBrl)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal monthlyAverageBrl = last12MonthsBrl.divide(TWELVE, 2, RoundingMode.HALF_UP);

        BigDecimal totalInvestedBrl = BigDecimal.ZERO;
        try {
            PortfolioSummaryDTO portfolioSummary = portfolioService.getPortfolioSummaryForUser(userId, null, false);
            if (portfolioSummary != null && portfolioSummary.getTotalInvestedBrl() != null) {
                totalInvestedBrl = portfolioSummary.getTotalInvestedBrl();
            }
        } catch (Exception ignored) {
            // Mantém YoC 0.00 se portfólio padrão ainda não existir
        }

        BigDecimal yieldOnCostPercent = totalInvestedBrl.compareTo(BigDecimal.ZERO) > 0
                ? last12MonthsBrl.multiply(HUNDRED).divide(totalInvestedBrl, 2, RoundingMode.HALF_UP)
                : ZERO_DISPLAY;

        // Cobertura de Assinaturas cruzando com CashFlowEntry da mesma competência
        List<CashFlowEntry> cashFlowEntries = cashFlowEntryRepository.findByUserIdAndCompetenceOrderByEntryDateDescIdDesc(userId, refComp);
        BigDecimal subscriptionsTotal = cashFlowEntries.stream()
                .filter(e -> e.getEntryType() == CashFlowEntryType.SUBSCRIPTION)
                .map(CashFlowEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal fixedExpensesTotal = cashFlowEntries.stream()
                .filter(e -> e.getEntryType() == CashFlowEntryType.FIXED_EXPENSE)
                .map(CashFlowEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal dividendsTotalMonth = receivedMonthBrl.add(provisionedMonthBrl).setScale(2, RoundingMode.HALF_UP);
        BigDecimal coveredAmount = subscriptionsTotal.compareTo(BigDecimal.ZERO) > 0
                ? dividendsTotalMonth.min(subscriptionsTotal).setScale(2, RoundingMode.HALF_UP)
                : ZERO_DISPLAY;
        BigDecimal remainingToCover = subscriptionsTotal.subtract(coveredAmount).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal coveragePercent = subscriptionsTotal.compareTo(BigDecimal.ZERO) > 0
                ? dividendsTotalMonth.multiply(HUNDRED).divide(subscriptionsTotal, 2, RoundingMode.HALF_UP)
                : (dividendsTotalMonth.compareTo(BigDecimal.ZERO) > 0 ? HUNDRED.setScale(2, RoundingMode.HALF_UP) : ZERO_DISPLAY);

        BigDecimal averageCoveragePercent = subscriptionsTotal.compareTo(BigDecimal.ZERO) > 0
                ? monthlyAverageBrl.multiply(HUNDRED).divide(subscriptionsTotal, 2, RoundingMode.HALF_UP)
                : (monthlyAverageBrl.compareTo(BigDecimal.ZERO) > 0 ? HUNDRED.setScale(2, RoundingMode.HALF_UP) : ZERO_DISPLAY);

        SubscriptionCoverageDTO coverage = new SubscriptionCoverageDTO(
                refComp,
                dividendsTotalMonth,
                monthlyAverageBrl,
                subscriptionsTotal,
                fixedExpensesTotal,
                coveredAmount,
                remainingToCover,
                coveragePercent,
                averageCoveragePercent
        );

        return new DividendsOverviewDTO(
                refComp,
                receivedMonthBrl,
                provisionedMonthBrl,
                last12MonthsBrl,
                monthlyAverageBrl,
                yieldOnCostPercent,
                coverage,
                monthEntries.stream().map(this::mapToDTO).toList()
        );
    }

    private BigDecimal convertToBrl(BigDecimal amount, CurrencyType currency) {
        if (currency == CurrencyType.USD) {
            BigDecimal usdRate = currencyService.getUsdToBrlRate();
            return FinancialMathEngine.convertUsdToBrl(amount, usdRate)
                    .setScale(FinancialMathEngine.MONEY_SCALE, RoundingMode.HALF_UP);
        }
        return amount.setScale(FinancialMathEngine.MONEY_SCALE, RoundingMode.HALF_UP);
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

    private DividendEntryResponseDTO mapToDTO(DividendEntry e) {
        return new DividendEntryResponseDTO(
                e.getId(),
                e.getTicker(),
                e.getAssetClass(),
                e.getDividendType(),
                e.getAmountBrl().setScale(2, RoundingMode.HALF_UP),
                e.getOriginalAmount().setScale(2, RoundingMode.HALF_UP),
                e.getCurrency(),
                e.getPaymentDate(),
                e.getCompetence(),
                e.getStatus(),
                e.getCreatedAt(),
                e.getUpdatedAt()
        );
    }
}
