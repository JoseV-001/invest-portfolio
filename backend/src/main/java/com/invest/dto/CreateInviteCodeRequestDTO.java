package com.invest.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record CreateInviteCodeRequestDTO(
        @Size(max = 120, message = "Etiqueta deve ter no máximo 120 caracteres.")
        String label,

        @Min(value = 1, message = "Validade em horas deve ser >= 1.")
        Integer expiresInHours,

        @Min(value = 1, message = "Limite de usos deve ser >= 1.")
        Integer maxUses
) {}
