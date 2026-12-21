package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.PapelUsuario;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdminEditarUsuarioRequestDTO(
    @NotBlank(message = "Nome completo e obrigatorio.")
    @Size(min = 2, max = 120, message = "Nome completo deve ter entre 2 e 120 caracteres.")
    String nomeCompleto,

    @NotBlank(message = "E-mail e obrigatorio.")
    @Email(message = "E-mail invalido.")
    @Size(max = 180)
    String email,

    @Size(max = 25, message = "Telefone invalido.")
    String telefone,

    @NotNull(message = "Papel do usuario e obrigatorio.")
    PapelUsuario papel
) {}
