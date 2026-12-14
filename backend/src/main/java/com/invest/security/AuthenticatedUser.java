package com.invest.security;

public record AuthenticatedUser(
        Long id,
        String email,
        String name,
        String role
) {}
