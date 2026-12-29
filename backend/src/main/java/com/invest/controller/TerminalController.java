package com.invest.controller;

import com.invest.dto.terminal.TerminalHistoryResponseDTO;
import com.invest.dto.terminal.TerminalSnapshotResponseDTO;
import com.invest.service.TerminalService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/terminal")
public class TerminalController {

    private final TerminalService terminalService;

    public TerminalController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    @GetMapping("/snapshot")
    public ResponseEntity<TerminalSnapshotResponseDTO> getSnapshot(
            @RequestParam(defaultValue = "false") boolean force) {
        return ResponseEntity.ok(terminalService.getSnapshot(force));
    }

    @GetMapping("/history")
    public ResponseEntity<TerminalHistoryResponseDTO> getHistory(
            @RequestParam String ticker,
            @RequestParam(defaultValue = "3mo") String range,
            @RequestParam(defaultValue = "false") boolean force) {
        return ResponseEntity.ok(terminalService.getHistory(ticker, range, force));
    }
}
