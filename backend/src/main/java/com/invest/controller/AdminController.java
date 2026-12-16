package com.invest.controller;

import com.invest.dto.*;
import com.invest.security.CurrentUserProvider;
import com.invest.service.AdminService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin")
public class AdminController {

    private final AdminService adminService;
    private final CurrentUserProvider currentUserProvider;

    public AdminController(AdminService adminService, CurrentUserProvider currentUserProvider) {
        this.adminService = adminService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/users")
    public ResponseEntity<List<AdminUserSummaryDTO>> listUsers() {
        return ResponseEntity.ok(adminService.listUsers());
    }

    @GetMapping("/logs")
    public ResponseEntity<AdminAuditLogPageDTO> listLogs(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(adminService.listLogs(userId, action, q, page, size));
    }

    @PostMapping("/impersonate/{targetUserId}")
    public ResponseEntity<UserDTO> impersonate(@PathVariable Long targetUserId) {
        return ResponseEntity.ok(adminService.startImpersonation(targetUserId));
    }

    @GetMapping("/invites")
    public ResponseEntity<List<InviteCodeDTO>> listInvites() {
        return ResponseEntity.ok(adminService.listInvites());
    }

    @PostMapping("/invites")
    public ResponseEntity<InviteCodeDTO> createInvite(
            @Valid @RequestBody(required = false) CreateInviteCodeRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(adminService.createInvite(currentUserProvider.getCurrentUserId(), request));
    }

    @DeleteMapping("/invites/{id}")
    public ResponseEntity<Void> deleteInvite(@PathVariable Long id) {
        adminService.deleteInvite(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/users/{userId}/reset-password")
    public ResponseEntity<AdminResetPasswordResponseDTO> resetPassword(
            @PathVariable Long userId,
            @Valid @RequestBody(required = false) AdminResetPasswordRequestDTO request) {
        return ResponseEntity.ok(adminService.resetUserPassword(userId, request));
    }
}
