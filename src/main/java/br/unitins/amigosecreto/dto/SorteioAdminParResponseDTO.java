package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.SorteioPar;
import java.time.OffsetDateTime;

public record SorteioAdminParResponseDTO(
    Long sorteadorId,
    String sorteadorNome,
    String sorteadorEmail,
    Long sorteadoId,
    String sorteadoNome,
    String sorteadoEmail,
    boolean ativo,
    boolean jaRevelado,
    OffsetDateTime primeiraRevelacaoEm
) {
    public static SorteioAdminParResponseDTO valueOf(SorteioPar par) {
        OffsetDateTime revelacaoEm = par.getPrimeiraRevelacaoEm();
        return new SorteioAdminParResponseDTO(
            par.getSorteador().getId(),
            par.getSorteador().getNomeCompleto(),
            par.getSorteador().getEmail(),
            par.getSorteado().getId(),
            par.getSorteado().getNomeCompleto(),
            par.getSorteado().getEmail(),
            par.isAtivo(),
            revelacaoEm != null,
            revelacaoEm
        );
    }
}
