package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.PapelSala;

public record UsuarioSalaResumoDTO(
    Long salaId,
    String salaNome,
    PapelSala papelSala
) {}
