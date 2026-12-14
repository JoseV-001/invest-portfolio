package com.invest.controller;

import com.invest.dto.TransactionRequestDTO;
import com.invest.dto.TransactionResponseDTO;
import com.invest.security.CurrentUserProvider;
import com.invest.service.PortfolioService;
import com.invest.service.TransactionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/transactions")
public class TransactionController {

    private final TransactionService transactionService;
    private final PortfolioService portfolioService;
    private final CurrentUserProvider currentUserProvider;

    public TransactionController(
            TransactionService transactionService,
            PortfolioService portfolioService,
            CurrentUserProvider currentUserProvider) {
        this.transactionService = transactionService;
        this.portfolioService = portfolioService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping
    public ResponseEntity<TransactionResponseDTO> createTransaction(@Valid @RequestBody TransactionRequestDTO request) {
        Long ownedId = portfolioService.resolvePortfolioIdForUser(currentUserProvider.getCurrentUserId(), request.getPortfolioId());
        request.setPortfolioId(ownedId);
        TransactionResponseDTO response = transactionService.createTransaction(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/batch")
    public ResponseEntity<List<TransactionResponseDTO>> createTransactionsBatch(
            @Valid @RequestBody List<@Valid TransactionRequestDTO> requests) {
        Long userId = currentUserProvider.getCurrentUserId();
        for (TransactionRequestDTO req : requests) {
            req.setPortfolioId(portfolioService.resolvePortfolioIdForUser(userId, req.getPortfolioId()));
        }
        List<TransactionResponseDTO> responses = transactionService.createTransactionsBatch(requests);
        return ResponseEntity.status(HttpStatus.CREATED).body(responses);
    }

    @GetMapping("/portfolio/{portfolioId}")
    public ResponseEntity<List<TransactionResponseDTO>> listTransactions(@PathVariable Long portfolioId) {
        Long ownedId = portfolioService.resolvePortfolioIdForUser(currentUserProvider.getCurrentUserId(), portfolioId);
        return ResponseEntity.ok(transactionService.listTransactionsByPortfolio(ownedId));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTransaction(@PathVariable Long id) {
        transactionService.deleteTransactionForUser(currentUserProvider.getCurrentUserId(), id);
        return ResponseEntity.noContent().build();
    }
}
