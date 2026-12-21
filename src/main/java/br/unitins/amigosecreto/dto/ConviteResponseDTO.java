package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.ConviteEmail;
import br.unitins.amigosecreto.model.StatusConvite;
import br.unitins.amigosecreto.service.TelefoneUtil;
import java.time.OffsetDateTime;

public record ConviteResponseDTO(
    Long id,
    Long salaId,
    String email,
    String nomeSugerido,
    String telefone,
    String telefoneFormatado,
    StatusConvite status,
    OffsetDateTime ultimoLembreteEm,
    OffsetDateTime dataCadastro
) {
    public static ConviteResponseDTO valueOf(ConviteEmail c) {
        return new ConviteResponseDTO(
            c.getId(),
            c.getSala().getId(),
            c.getEmail(),
            c.getNomeSugerido(),
            c.getTelefone(),
            TelefoneUtil.formatar(c.getTelefone()),
            c.getStatus(),
            c.getUltimoLembreteEm(),
            c.getDataCadastro()
        );
    }
}
