package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RedefinirSenhaRequestDTO(
    @NotBlank(message = "Token e obrigatorio.")
    @Size(min = 16, max = 256, message = "Token invalido.")
    String token,

    @NotBlank(message = "Nova senha e obrigatoria.")
    @Size(min = 8, max = 128, message = "Nova senha deve ter entre 8 e 128 caracteres.")
    String novaSenha
) {}
