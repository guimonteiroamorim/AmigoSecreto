package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequestDTO(
    @NotBlank(message = "E-mail e obrigatorio.")
    @Email(message = "E-mail invalido.")
    @Size(max = 180)
    String email,

    @NotBlank(message = "Senha e obrigatoria.")
    @Size(min = 1, max = 128)
    String senha
) {}
