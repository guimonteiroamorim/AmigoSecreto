package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.Portfolio;
import java.util.List;

/**
 * Perfil publico de um familiar compartilhado entre salas do usuario autenticado.
 * NUNCA expoe e-mail, telefone ou identificadores internos sensiveis.
 */
public record FamiliaPerfilResponseDTO(
    Long usuarioId,
    String nomeExibicao,
    boolean possuiFoto,
    String fotoUrl,
    String desejosPresente,
    String observacoesExtras,
    List<String> salasEmComum
) {
    public static FamiliaPerfilResponseDTO valueOf(Portfolio portfolio, List<String> salasEmComum) {
        Long uid = portfolio.getUsuario().getId();
        boolean temFoto = portfolio.possuiFoto();
        return new FamiliaPerfilResponseDTO(
            uid,
            portfolio.getNomeExibicao(),
            temFoto,
            temFoto ? "/api/perfis/familia/" + uid + "/foto" : null,
            portfolio.getDesejosPresente(),
            portfolio.getObservacoesExtras(),
            salasEmComum != null ? List.copyOf(salasEmComum) : List.of()
        );
    }
}
