package br.unitins.amigosecreto.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record SorteioAdminTodosResponseDTO(
    Long salaId,
    String nomeSala,
    Integer rodada,
    OffsetDateTime sorteadoEm,
    List<SorteioAdminParResponseDTO> pares
) {}
