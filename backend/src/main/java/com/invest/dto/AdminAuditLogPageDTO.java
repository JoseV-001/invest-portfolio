package com.invest.dto;

import java.util.List;

public record AdminAuditLogPageDTO(
        List<AuditLogDTO> items,
        long total,
        int page,
        int size
) {}
