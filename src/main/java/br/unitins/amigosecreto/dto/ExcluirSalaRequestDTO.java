package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.Size;

public record ExcluirSalaRequestDTO(
    @Size(max = 128)
    String senha,

    @Size(max = 120)
    String confirmacaoNomeSala
) {}
