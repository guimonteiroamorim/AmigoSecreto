package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.PapelUsuario;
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
    List<String> salasEmComum,
    boolean adminSistema,
    List<String> salasQueOrganiza
) {
    public static FamiliaPerfilResponseDTO valueOf(Portfolio portfolio, List<String> salasEmComum) {
        return valueOf(portfolio, salasEmComum, List.of());
    }

    public static FamiliaPerfilResponseDTO valueOf(
        Portfolio portfolio,
        List<String> salasEmComum,
        List<String> salasQueOrganiza
    ) {
        Long uid = portfolio.getUsuario().getId();
        boolean temFoto = portfolio.possuiFoto();
        boolean ehAdminSistema = portfolio.getUsuario() != null
            && portfolio.getUsuario().getPapel() == PapelUsuario.ADMIN;
        return new FamiliaPerfilResponseDTO(
            uid,
            portfolio.getNomeExibicao(),
            temFoto,
            temFoto ? "/api/perfis/familia/" + uid + "/foto" : null,
            portfolio.getDesejosPresente(),
            portfolio.getObservacoesExtras(),
            salasEmComum != null ? List.copyOf(salasEmComum) : List.of(),
            ehAdminSistema,
            salasQueOrganiza != null ? List.copyOf(salasQueOrganiza) : List.of()
        );
    }
}
