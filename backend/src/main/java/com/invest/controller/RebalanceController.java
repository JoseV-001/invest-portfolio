package com.invest.controller;

import com.invest.dto.AllocationTargetDTO;
import com.invest.dto.AllocationTargetsRequestDTO;
import com.invest.dto.RebalanceSimulateRequestDTO;
import com.invest.dto.RebalanceSuggestionDTO;
import com.invest.service.AllocationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/rebalance")
public class RebalanceController {

    private static final Long DEFAULT_PORTFOLIO_ID = 1L;

    private final AllocationService allocationService;

    public RebalanceController(AllocationService allocationService) {
        this.allocationService = allocationService;
    }

    @GetMapping("/targets")
    public ResponseEntity<List<AllocationTargetDTO>> getTargets(
            @RequestParam(defaultValue = "1") Long portfolioId) {
        return ResponseEntity.ok(allocationService.getAllocations(portfolioId != null ? portfolioId : DEFAULT_PORTFOLIO_ID));
    }

    @PutMapping("/targets")
    public ResponseEntity<List<AllocationTargetDTO>> updateTargets(
            @RequestParam(defaultValue = "1") Long portfolioId,
            @Valid @RequestBody AllocationTargetsRequestDTO request) {
        return ResponseEntity.ok(allocationService.updateAllocations(
                portfolioId != null ? portfolioId : DEFAULT_PORTFOLIO_ID, request));
    }

    @PostMapping("/simulate")
    public ResponseEntity<RebalanceSuggestionDTO> simulate(
            @RequestParam(defaultValue = "1") Long portfolioId,
            @Valid @RequestBody RebalanceSimulateRequestDTO request) {
        return ResponseEntity.ok(allocationService.suggestRebalance(
                portfolioId != null ? portfolioId : DEFAULT_PORTFOLIO_ID, request.contributionAmount()));
    }
}
