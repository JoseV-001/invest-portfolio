package com.invest.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;

@Data
public class AiChatRequestDTO {
    private Long portfolioId = 1L;

    @jakarta.validation.constraints.Pattern(
            regexp = "^$|\\d{4}-\\d{2}",
            message = "competence deve estar no formato YYYY-MM"
    )
    private String competence;

    @NotBlank(message = "A mensagem não pode estar vazia")
    private String message;

    private String model;

    private List<AiChatTurnDTO> history = List.of();
}
