package com.invest.controller;

import com.invest.dto.PortfolioBenchmarkResponseDTO;
import com.invest.service.BenchmarkService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/portfolio")
public class BenchmarkController {

    private final BenchmarkService benchmarkService;

    public BenchmarkController(BenchmarkService benchmarkService) {
        this.benchmarkService = benchmarkService;
    }

    @GetMapping("/benchmark")
    public ResponseEntity<PortfolioBenchmarkResponseDTO> getBenchmark(
            @RequestParam(defaultValue = "1") Long portfolioId,
            @RequestParam(defaultValue = "12") int months) {
        return ResponseEntity.ok(benchmarkService.getBenchmarkComparison(portfolioId, months));
    }
}
