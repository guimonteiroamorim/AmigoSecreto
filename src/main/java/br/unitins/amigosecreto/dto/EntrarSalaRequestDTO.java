package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EntrarSalaRequestDTO(
    @NotBlank(message = "Codigo de convite e obrigatorio.")
    @Size(min = 6, max = 64, message = "Codigo de convite invalido.")
    String codigoConvite
) {}
