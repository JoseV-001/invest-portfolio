package com.invest.dto;

public record AuthResponseDTO(
        String token,
        UserDTO user
) {}
