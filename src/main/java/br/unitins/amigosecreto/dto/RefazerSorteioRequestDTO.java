package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefazerSorteioRequestDTO(
    @AssertTrue(message = "Confirmacao explicita (confirmacao=true) e obrigatoria para refazer o sorteio.")
    boolean confirmacao,

    @NotBlank(message = "Motivo e obrigatorio para refazer o sorteio.")
    @Size(min = 5, max = 300, message = "Motivo deve ter entre 5 e 300 caracteres.")
    String motivo
) {}
