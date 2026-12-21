package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.SorteioPar;

public record SorteioAdminParResponseDTO(
    Long sorteadorId,
    String sorteadorNome,
    String sorteadorEmail,
    Long sorteadoId,
    String sorteadoNome,
    String sorteadoEmail,
    boolean ativo
) {
    public static SorteioAdminParResponseDTO valueOf(SorteioPar par) {
        return new SorteioAdminParResponseDTO(
            par.getSorteador().getId(),
            par.getSorteador().getNomeCompleto(),
            par.getSorteador().getEmail(),
            par.getSorteado().getId(),
            par.getSorteado().getNomeCompleto(),
            par.getSorteado().getEmail(),
            par.isAtivo()
        );
    }
}
