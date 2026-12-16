package com.invest.dto;

import jakarta.validation.constraints.Size;

public record AdminResetPasswordRequestDTO(
        @Size(min = 8, max = 100, message = "A senha temporária deve ter no mínimo 8 caracteres.")
        String temporaryPassword
) {}
