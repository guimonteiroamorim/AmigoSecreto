package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.SorteioPar;
import br.unitins.amigosecreto.model.Usuario;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MeuSorteioResponseDTO(
    Long salaId,
    String descricaoSala,
    Integer rodada,
    OffsetDateTime sorteadoEm,
    boolean jaRevelado,
    OffsetDateTime primeiraRevelacaoEm,
    Long amigoUsuarioId,
    String nomeExibicao,
    boolean possuiFoto,
    String fotoUrl,
    String desejosPresente,
    String observacoesExtras
) {
    public static MeuSorteioResponseDTO valueOf(Sala sala, SorteioPar par, Portfolio portfolioSorteado) {
        Usuario sorteado = par.getSorteado();
        boolean temFoto = portfolioSorteado != null && portfolioSorteado.possuiFoto();
        String nome = portfolioSorteado != null ? portfolioSorteado.getNomeExibicao() : sorteado.getNomeCompleto();
        String fotoUrl = temFoto ? "/api/salas/" + sala.getId() + "/portfolios/" + sorteado.getId() + "/foto" : null;
        OffsetDateTime revelacaoEm = par.getPrimeiraRevelacaoEm();
        return new MeuSorteioResponseDTO(
            sala.getId(),
            sala.getDescricao(),
            par.getRodada(),
            sala.getSorteadoEm(),
            revelacaoEm != null,
            revelacaoEm,
            sorteado.getId(),
            nome,
            temFoto,
            fotoUrl,
            portfolioSorteado != null ? portfolioSorteado.getDesejosPresente() : null,
            portfolioSorteado != null ? portfolioSorteado.getObservacoesExtras() : null
        );
    }
}
