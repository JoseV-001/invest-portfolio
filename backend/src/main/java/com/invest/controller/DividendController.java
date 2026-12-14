package com.invest.controller;

import com.invest.dto.DividendEntryRequestDTO;
import com.invest.dto.DividendEntryResponseDTO;
import com.invest.dto.DividendsOverviewDTO;
import com.invest.security.CurrentUserProvider;
import com.invest.service.DividendService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

@RestController
@RequestMapping("/dividends")
public class DividendController {

    private static final ZoneId BRT = ZoneId.of("America/Sao_Paulo");

    private final DividendService dividendService;
    private final CurrentUserProvider currentUserProvider;

    public DividendController(DividendService dividendService, CurrentUserProvider currentUserProvider) {
        this.dividendService = dividendService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping
    public ResponseEntity<List<DividendEntryResponseDTO>> list(
            @RequestParam(required = false) String competence) {
        return ResponseEntity.ok(dividendService.listEntries(currentUserProvider.getCurrentUserId(), competence));
    }

    @PostMapping
    public ResponseEntity<DividendEntryResponseDTO> create(
            @Valid @RequestBody DividendEntryRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(dividendService.createEntry(currentUserProvider.getCurrentUserId(), request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<DividendEntryResponseDTO> update(
            @PathVariable Long id,
            @Valid @RequestBody DividendEntryRequestDTO request) {
        return ResponseEntity.ok(dividendService.updateEntry(currentUserProvider.getCurrentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        dividendService.deleteEntry(currentUserProvider.getCurrentUserId(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/summary")
    public ResponseEntity<DividendsOverviewDTO> summary(
            @RequestParam(required = false) String competence) {
        String resolved = (competence == null || competence.isBlank())
                ? YearMonth.now(BRT).toString()
                : competence.trim();
        return ResponseEntity.ok(dividendService.getSummary(currentUserProvider.getCurrentUserId(), resolved));
    }
}
