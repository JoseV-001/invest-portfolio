package com.invest.dto;

public record UserDTO(
        Long id,
        String name,
        String email,
        String role,
        Long portfolioId,
        boolean mustChangePassword
) {}
