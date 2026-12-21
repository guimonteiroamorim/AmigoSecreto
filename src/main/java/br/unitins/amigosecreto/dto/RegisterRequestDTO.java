package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequestDTO(
    @NotBlank(message = "Nome completo e obrigatorio.")
    @Size(min = 2, max = 120, message = "Nome completo deve ter entre 2 e 120 caracteres.")
    String nomeCompleto,

    @NotBlank(message = "E-mail e obrigatorio.")
    @Email(message = "E-mail invalido.")
    @Size(max = 180, message = "E-mail deve ter no maximo 180 caracteres.")
    String email,

    @NotBlank(message = "Senha e obrigatoria.")
    @Size(min = 8, max = 128, message = "Senha deve ter entre 8 e 128 caracteres.")
    String senha,

    @NotBlank(message = "Telefone (WhatsApp) e obrigatorio.")
    @Size(min = 10, max = 25, message = "Telefone invalido. Informe DDD + numero (ex.: (63) 99999-9999).")
    String telefone
) {}
