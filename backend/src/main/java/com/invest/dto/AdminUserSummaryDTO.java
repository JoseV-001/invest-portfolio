package com.invest.dto;

import java.time.Instant;

public record AdminUserSummaryDTO(
        Long id,
        String name,
        String email,
        String role,
        boolean mustChangePassword,
        Instant createdAt,
        int positionsCount,
        int cashFlowCount,
        Instant lastLoginAt,
        String lastLoginIp
) {}
