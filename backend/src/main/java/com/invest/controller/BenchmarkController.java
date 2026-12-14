package com.invest.controller;

import com.invest.dto.PortfolioBenchmarkResponseDTO;
import com.invest.security.CurrentUserProvider;
import com.invest.service.BenchmarkService;
import com.invest.service.PortfolioService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/portfolio")
public class BenchmarkController {

    private final BenchmarkService benchmarkService;
    private final PortfolioService portfolioService;
    private final CurrentUserProvider currentUserProvider;

    public BenchmarkController(
            BenchmarkService benchmarkService,
            PortfolioService portfolioService,
            CurrentUserProvider currentUserProvider) {
        this.benchmarkService = benchmarkService;
        this.portfolioService = portfolioService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/benchmark")
    public ResponseEntity<PortfolioBenchmarkResponseDTO> getBenchmark(
            @RequestParam(defaultValue = "1") Long portfolioId,
            @RequestParam(defaultValue = "12") int months) {
        Long ownedId = portfolioService.resolvePortfolioIdForUser(currentUserProvider.getCurrentUserId(), portfolioId);
        return ResponseEntity.ok(benchmarkService.getBenchmarkComparison(ownedId, months));
    }
}
