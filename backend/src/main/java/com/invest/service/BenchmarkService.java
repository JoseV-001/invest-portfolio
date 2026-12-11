package com.invest.service;

import com.invest.domain.enums.CurrencyType;
import com.invest.domain.model.CurrencyExchangeRate;
import com.invest.dto.PortfolioBenchmarkResponseDTO;
import com.invest.dto.PortfolioBenchmarkResponseDTO.BenchmarkPointDTO;
import com.invest.dto.PortfolioEvolutionPointDTO;
import com.invest.provider.bcb.BcbCdiClient;
import com.invest.provider.bcb.BcbCdiClient.DailyCdiRate;
import com.invest.repository.CurrencyExchangeRateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class BenchmarkService {

    private static final Logger log = LoggerFactory.getLogger(BenchmarkService.class);
    private static final ZoneId BRT = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter MONTH_LABEL_FMT = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO_DISPLAY = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final AnalyticsService analyticsService;
    private final BcbCdiClient bcbCdiClient;
    private final CurrencyExchangeRateRepository fxRepository;
    private final CurrencyService currencyService;

    public BenchmarkService(
            AnalyticsService analyticsService,
            BcbCdiClient bcbCdiClient,
            CurrencyExchangeRateRepository fxRepository,
            CurrencyService currencyService) {
        this.analyticsService = analyticsService;
        this.bcbCdiClient = bcbCdiClient;
        this.fxRepository = fxRepository;
        this.currencyService = currencyService;
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "portfolio_benchmark", key = "#portfolioId + '_' + #months")
    public PortfolioBenchmarkResponseDTO getBenchmarkComparison(Long portfolioId, int months) {
        int safeMonths = (months <= 6) ? 6 : 12;
        YearMonth currentYm = YearMonth.now(BRT);
        List<YearMonth> window = new ArrayList<>(safeMonths);
        for (int i = safeMonths - 1; i >= 0; i--) {
            window.add(currentYm.minusMonths(i));
        }

        LocalDate windowStart = window.get(0).atDay(1);
        LocalDate today = LocalDate.now(BRT);

        // 1. Evolução da carteira mapeada por competência (último ponto disponível de cada mês)
        List<PortfolioEvolutionPointDTO> evolution = analyticsService.getPortfolioEvolution(portfolioId);
        Map<String, BigDecimal> portfolioReturnByMonth = new HashMap<>();
        for (PortfolioEvolutionPointDTO pt : evolution) {
            if (pt.getDate() != null && pt.getDate().length() >= 7 && pt.getReturnPercent() != null) {
                portfolioReturnByMonth.put(pt.getDate().substring(0, 7), pt.getReturnPercent());
            }
        }

        // 2. Série diária do CDI (100% CDI acumulado via cache cdi_rates)
        List<DailyCdiRate> cdiRates = loadCdiSafely(windowStart, today);

        // 3. Série histórica USD/BRL (filtragem em Java evita erro de cast currency_enum no PostgreSQL)
        List<CurrencyExchangeRate> fxRates = fxRepository.findAllByOrderByTimestampAsc().stream()
                .filter(fx -> fx.getFromCurrency() == CurrencyType.USD && fx.getToCurrency() == CurrencyType.BRL)
                .toList();
        BigDecimal currentUsd = currencyService.getUsdToBrlRate();
        BigDecimal baseUsd = resolveFxAtOrBefore(fxRates, windowStart, currentUsd);

        BigDecimal accumulatedCdiFactor = BigDecimal.ONE;
        int cdiIdx = 0;
        BigDecimal lastPortfolioRet = ZERO_DISPLAY;

        List<BenchmarkPointDTO> series = new ArrayList<>(safeMonths);
        for (YearMonth ym : window) {
            LocalDate monthEnd = ym.equals(currentYm) ? today : ym.atEndOfMonth();

            while (cdiIdx < cdiRates.size() && !cdiRates.get(cdiIdx).date().isAfter(monthEnd)) {
                BigDecimal dailyRate = cdiRates.get(cdiIdx++).dailyRatePercent();
                BigDecimal factor = BigDecimal.ONE.add(dailyRate.divide(HUNDRED, 12, RoundingMode.HALF_UP));
                accumulatedCdiFactor = accumulatedCdiFactor.multiply(factor).setScale(12, RoundingMode.HALF_UP);
            }

            BigDecimal cdiAccPct = accumulatedCdiFactor.subtract(BigDecimal.ONE)
                    .multiply(HUNDRED)
                    .setScale(2, RoundingMode.HALF_UP);

            if (portfolioReturnByMonth.containsKey(ym.toString())) {
                lastPortfolioRet = portfolioReturnByMonth.get(ym.toString()).setScale(2, RoundingMode.HALF_UP);
            }

            BigDecimal monthFx = ym.equals(currentYm)
                    ? currentUsd
                    : resolveFxAtOrBefore(fxRates, monthEnd, currentUsd);
            BigDecimal usdChangePct = (baseUsd != null && baseUsd.compareTo(BigDecimal.ZERO) > 0)
                    ? monthFx.subtract(baseUsd).multiply(HUNDRED).divide(baseUsd, 2, RoundingMode.HALF_UP)
                    : ZERO_DISPLAY;

            series.add(new BenchmarkPointDTO(
                    ym.toString(),
                    ym.format(MONTH_LABEL_FMT),
                    lastPortfolioRet,
                    cdiAccPct,
                    usdChangePct
            ));
        }

        BenchmarkPointDTO last = series.get(series.size() - 1);
        return new PortfolioBenchmarkResponseDTO(
                safeMonths,
                last.portfolioReturnPercent(),
                last.cdiAccumulatedPercent(),
                last.usdBrlChangePercent(),
                series
        );
    }

    private List<DailyCdiRate> loadCdiSafely(LocalDate start, LocalDate end) {
        try {
            return bcbCdiClient.fetchDailyCdiRates(start, end);
        } catch (Exception ex) {
            log.warn("Falha ao carregar CDI para benchmark: {}. Retornando 0% CDI.", ex.getClass().getSimpleName());
            return List.of();
        }
    }

    private BigDecimal resolveFxAtOrBefore(List<CurrencyExchangeRate> rates, LocalDate date, BigDecimal fallback) {
        BigDecimal latest = null;
        for (CurrencyExchangeRate fx : rates) {
            LocalDate fxDate = fx.getTimestamp().atZone(BRT).toLocalDate();
            if (!fxDate.isAfter(date)) {
                latest = fx.getRate();
            } else {
                break;
            }
        }
        return (latest != null && latest.compareTo(BigDecimal.ZERO) > 0) ? latest : fallback;
    }
}
