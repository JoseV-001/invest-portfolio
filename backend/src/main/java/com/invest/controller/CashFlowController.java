package com.invest.controller;

import com.invest.dto.CashFlowEntryRequestDTO;
import com.invest.dto.CashFlowEntryResponseDTO;
import com.invest.dto.CashFlowHistoryResponseDTO;
import com.invest.dto.CashFlowInstallmentBatchRequestDTO;
import com.invest.dto.CashFlowSummaryDTO;
import com.invest.dto.PurchaseSimulationRequestDTO;
import com.invest.dto.PurchaseSimulationResponseDTO;
import com.invest.security.CurrentUserProvider;
import com.invest.service.CashFlowService;
import com.invest.service.PurchaseSimulatorService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

@RestController
@RequestMapping("/cash-flow")
public class CashFlowController {

    private static final ZoneId BRT = ZoneId.of("America/Sao_Paulo");

    private final CashFlowService cashFlowService;
    private final PurchaseSimulatorService purchaseSimulatorService;
    private final CurrentUserProvider currentUserProvider;

    public CashFlowController(
            CashFlowService cashFlowService,
            PurchaseSimulatorService purchaseSimulatorService,
            CurrentUserProvider currentUserProvider) {
        this.cashFlowService = cashFlowService;
        this.purchaseSimulatorService = purchaseSimulatorService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    public ResponseEntity<List<CashFlowEntryResponseDTO>> listEntries(
            @RequestParam(required = false) String competence) {
        String resolved = resolveCompetence(competence);
        return ResponseEntity.ok(cashFlowService.listByCompetence(currentUserProvider.getCurrentUserId(), resolved));
    }

    @PostMapping
    public ResponseEntity<CashFlowEntryResponseDTO> createEntry(
            @Valid @RequestBody CashFlowEntryRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cashFlowService.createEntry(currentUserProvider.getCurrentUserId(), request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CashFlowEntryResponseDTO> updateEntry(
            @PathVariable Long id,
            @Valid @RequestBody CashFlowEntryRequestDTO request) {
        return ResponseEntity.ok(cashFlowService.updateEntry(currentUserProvider.getCurrentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteEntry(@PathVariable Long id) {
        cashFlowService.deleteEntry(currentUserProvider.getCurrentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/installments")
    public ResponseEntity<List<CashFlowEntryResponseDTO>> createInstallmentsBatch(
            @Valid @RequestBody CashFlowInstallmentBatchRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cashFlowService.createInstallmentsBatch(currentUserProvider.getCurrentUserId(), request));
    }

    @DeleteMapping("/installments/{groupId}")
    public ResponseEntity<Void> deleteInstallmentGroup(@PathVariable String groupId) {
        cashFlowService.deleteInstallmentGroup(currentUserProvider.getCurrentUserId(), groupId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/clone-recurring")
    public ResponseEntity<List<CashFlowEntryResponseDTO>> cloneRecurring(
            @RequestParam String targetCompetence) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cashFlowService.cloneRecurringEntries(currentUserProvider.getCurrentUserId(), targetCompetence));
    }

    @GetMapping("/summary")
    public ResponseEntity<CashFlowSummaryDTO> getSummary(
            @RequestParam(required = false) String competence,
            @RequestParam(defaultValue = "true") boolean includePortfolio) {
        String resolved = resolveCompetence(competence);
        return ResponseEntity.ok(cashFlowService.getSummary(currentUserProvider.getCurrentUserId(), resolved, includePortfolio));
    }

    @GetMapping("/history")
    public ResponseEntity<CashFlowHistoryResponseDTO> getHistory(
            @RequestParam(defaultValue = "12") int months,
            @RequestParam(required = false) String competence) {
        String resolved = resolveCompetence(competence);
        return ResponseEntity.ok(cashFlowService.getHistory(currentUserProvider.getCurrentUserId(), months, resolved));
    }

    @PostMapping("/simulate-purchase")
    public ResponseEntity<PurchaseSimulationResponseDTO> simulatePurchase(
            @Valid @RequestBody PurchaseSimulationRequestDTO request) {
        return ResponseEntity.ok(purchaseSimulatorService.simulatePurchase(currentUserProvider.getCurrentUserId(), request));
    }

    private String resolveCompetence(String raw) {
        return (raw == null || raw.isBlank()) ? YearMonth.now(BRT).toString() : raw.trim();
    }
}
