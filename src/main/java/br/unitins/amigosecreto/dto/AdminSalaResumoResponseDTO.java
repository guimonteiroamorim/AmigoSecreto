package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.StatusSala;

public record AdminSalaResumoResponseDTO(
    Long id,
    String nome,
    StatusSala status,
    boolean modoTeste,
    long totalParticipantes
) {}
