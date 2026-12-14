package com.invest.controller;

import com.invest.dto.AllocationTargetDTO;
import com.invest.dto.AllocationTargetsRequestDTO;
import com.invest.dto.RebalanceSimulateRequestDTO;
import com.invest.dto.RebalanceSuggestionDTO;
import com.invest.security.CurrentUserProvider;
import com.invest.service.AllocationService;
import com.invest.service.PortfolioService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/rebalance")
public class RebalanceController {

    private static final Long DEFAULT_PORTFOLIO_ID = 1L;

    private final AllocationService allocationService;
    private final PortfolioService portfolioService;
    private final CurrentUserProvider currentUserProvider;

    public RebalanceController(
            AllocationService allocationService,
            PortfolioService portfolioService,
            CurrentUserProvider currentUserProvider) {
        this.allocationService = allocationService;
        this.portfolioService = portfolioService;
        this.currentUserProvider = currentUserProvider;
    }

    private Long own(Long requestedPortfolioId) {
        return portfolioService.resolvePortfolioIdForUser(
                currentUserProvider.getCurrentUserId(),
                requestedPortfolioId != null ? requestedPortfolioId : DEFAULT_PORTFOLIO_ID);
    }

    @GetMapping("/targets")
    public ResponseEntity<List<AllocationTargetDTO>> getTargets(
            @RequestParam(defaultValue = "1") Long portfolioId) {
        return ResponseEntity.ok(allocationService.getAllocations(own(portfolioId)));
    }

    @PutMapping("/targets")
    public ResponseEntity<List<AllocationTargetDTO>> updateTargets(
            @RequestParam(defaultValue = "1") Long portfolioId,
            @Valid @RequestBody AllocationTargetsRequestDTO request) {
        return ResponseEntity.ok(allocationService.updateAllocations(own(portfolioId), request));
    }

    @PostMapping("/simulate")
    public ResponseEntity<RebalanceSuggestionDTO> simulate(
            @RequestParam(defaultValue = "1") Long portfolioId,
            @Valid @RequestBody RebalanceSimulateRequestDTO request) {
        return ResponseEntity.ok(allocationService.suggestRebalance(own(portfolioId), request.contributionAmount()));
    }
}
