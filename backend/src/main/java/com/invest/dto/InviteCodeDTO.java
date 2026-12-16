package com.invest.dto;

import java.time.Instant;

public record InviteCodeDTO(
        Long id,
        String code,
        String label,
        Integer maxUses,
        int usedCount,
        Instant expiresAt,
        boolean active,
        String status,
        Instant createdAt
) {}
