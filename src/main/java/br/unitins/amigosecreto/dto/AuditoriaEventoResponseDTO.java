package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.AuditoriaEvento;
import java.time.OffsetDateTime;

public record AuditoriaEventoResponseDTO(
    Long id,
    AcaoAuditoria acao,
    String detalhe,
    OffsetDateTime ocorridoEm,
    Long usuarioId,
    String usuarioNome,
    Long salaId,
    String salaNome
) {
    public static AuditoriaEventoResponseDTO valueOf(AuditoriaEvento ev) {
        Long uid = ev.getUsuario() != null ? ev.getUsuario().getId() : null;
        String uNome = ev.getUsuario() != null ? ev.getUsuario().getNomeCompleto() : "Sistema";
        Long sid = ev.getSala() != null ? ev.getSala().getId() : null;
        String sNome = ev.getSala() != null
            ? ev.getSala().getNome()
            : ev.getSalaNomeSnapshot();
        return new AuditoriaEventoResponseDTO(
            ev.getId(),
            ev.getAcao(),
            ev.getDetalhe(),
            ev.getOcorridoEm(),
            uid,
            uNome,
            sid,
            sNome
        );
    }
}
