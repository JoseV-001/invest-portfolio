package com.invest.dto;

import java.time.Instant;

public record AuditLogDTO(
        Long id,
        Long userId,
        String userEmail,
        String userName,
        String action,
        String details,
        String ipAddress,
        String userAgent,
        Instant createdAt
) {}
