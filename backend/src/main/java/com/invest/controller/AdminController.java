package com.invest.controller;

import com.invest.dto.AdminAuditLogPageDTO;
import com.invest.dto.AdminUserSummaryDTO;
import com.invest.dto.UserDTO;
import com.invest.service.AdminService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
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
}
