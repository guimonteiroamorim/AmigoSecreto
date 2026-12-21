package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.PapelSala;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.service.TelefoneUtil;
import java.time.OffsetDateTime;

public record ParticipanteAdminItemDTO(
    Long usuarioId,
    String nomeCompleto,
    String email,
    String telefone,
    String telefoneFormatado,
    PapelSala papelSala,
    boolean confirmado,
    OffsetDateTime confirmadoEm,
    OffsetDateTime ultimoLembreteEm
) {
    public static ParticipanteAdminItemDTO valueOf(ParticipacaoSala ps) {
        return new ParticipanteAdminItemDTO(
            ps.getUsuario().getId(),
            ps.getUsuario().getNomeCompleto(),
            ps.getUsuario().getEmail(),
            ps.getUsuario().getTelefone(),
            TelefoneUtil.formatar(ps.getUsuario().getTelefone()),
            ps.getPapelSala(),
            ps.isConfirmado(),
            ps.getConfirmadoEm(),
            ps.getUltimoLembreteEm()
        );
    }
}
