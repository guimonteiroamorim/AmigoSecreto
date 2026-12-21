package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.PapelUsuario;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdminCriarUsuarioRequestDTO(
    @NotBlank(message = "Nome completo e obrigatorio.")
    @Size(min = 2, max = 120, message = "Nome completo deve ter entre 2 e 120 caracteres.")
    String nomeCompleto,

    @NotBlank(message = "E-mail e obrigatorio.")
    @Email(message = "E-mail invalido.")
    @Size(max = 180)
    String email,

    @NotBlank(message = "Telefone (WhatsApp) com DDD e obrigatorio.")
    @Size(min = 10, max = 25, message = "Informe um telefone valido com DDD.")
    String telefone,

    @NotBlank(message = "Senha inicial e obrigatoria.")
    @Size(min = 8, max = 128, message = "A senha deve ter no minimo 8 caracteres.")
    String senha,

    @NotNull(message = "Papel do usuario e obrigatorio.")
    PapelUsuario papel
) {}
