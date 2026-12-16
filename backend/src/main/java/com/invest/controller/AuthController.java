package com.invest.controller;

import com.invest.dto.AuthLoginRequestDTO;
import com.invest.dto.AuthRegisterRequestDTO;
import com.invest.dto.AuthResponseDTO;
import com.invest.dto.ChangePasswordRequestDTO;
import com.invest.dto.UserDTO;
import com.invest.security.CurrentUserProvider;
import com.invest.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
public class AuthController {

    private final AuthService authService;
    private final CurrentUserProvider currentUserProvider;

    public AuthController(AuthService authService, CurrentUserProvider currentUserProvider) {
        this.authService = authService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "ok"));
    }

    @PostMapping("/auth/register")
    public ResponseEntity<AuthResponseDTO> register(@Valid @RequestBody AuthRegisterRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<AuthResponseDTO> login(@Valid @RequestBody AuthLoginRequestDTO request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/auth/me")
    public ResponseEntity<UserDTO> me() {
        return ResponseEntity.ok(authService.getUserById(currentUserProvider.getCurrentUserId()));
    }

    @PostMapping("/auth/change-password")
    public ResponseEntity<UserDTO> changePassword(@Valid @RequestBody ChangePasswordRequestDTO request) {
        return ResponseEntity.ok(authService.changePassword(currentUserProvider.getCurrentUserId(), request));
    }
}
