package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.AssertTrue;

public record ExecutarSorteioRequestDTO(
    @AssertTrue(message = "Confirmacao explicita (confirmacao=true) e obrigatoria para disparar o sorteio manualmente.")
    boolean confirmacao
) {}
