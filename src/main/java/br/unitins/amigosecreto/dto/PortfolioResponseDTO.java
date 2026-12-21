package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.Portfolio;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * DTO publico para integrantes da mesma sala.
 * Nunca expoe email nem keycloakId do participante.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PortfolioResponseDTO(
    Long usuarioId,
    String nomeExibicao,
    boolean possuiFoto,
    String fotoUrl,
    String desejosPresente,
    String observacoesExtras
) {
    public static PortfolioResponseDTO valueOf(Portfolio portfolio, Long salaId) {
        String url = null;
        if (portfolio.possuiFoto() && salaId != null) {
            url = "/api/salas/" + salaId + "/portfolios/" + portfolio.getUsuario().getId() + "/foto";
        }
        return new PortfolioResponseDTO(
            portfolio.getUsuario().getId(),
            portfolio.getNomeExibicao(),
            portfolio.possuiFoto(),
            url,
            portfolio.getDesejosPresente(),
            portfolio.getObservacoesExtras()
        );
    }

    public static PortfolioResponseDTO valueOfMeu(Portfolio portfolio) {
        return new PortfolioResponseDTO(
            portfolio.getUsuario().getId(),
            portfolio.getNomeExibicao(),
            portfolio.possuiFoto(),
            portfolio.possuiFoto() ? "/api/portfolio/meu/foto" : null,
            portfolio.getDesejosPresente(),
            portfolio.getObservacoesExtras()
        );
    }
}
