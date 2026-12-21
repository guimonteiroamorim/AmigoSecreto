package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.ParticipacaoSala;
import java.time.OffsetDateTime;

public record ParticipacaoResponseDTO(
    Long salaId,
    Long usuarioId,
    boolean confirmado,
    OffsetDateTime confirmadoEm
) {
    public static ParticipacaoResponseDTO valueOf(ParticipacaoSala ps) {
        return new ParticipacaoResponseDTO(
            ps.getSala().getId(),
            ps.getUsuario().getId(),
            ps.isConfirmado(),
            ps.getConfirmadoEm()
        );
    }
}
