package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AtualizarTelefoneRequestDTO(
    @NotBlank(message = "Telefone (WhatsApp) e obrigatorio.")
    @Size(min = 10, max = 25, message = "Telefone invalido. Informe DDD + numero (ex.: (63) 99999-9999).")
    String telefone
) {}
