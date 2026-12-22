package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.PapelSala;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusSala;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record SalaResponseDTO(
    Long id,
    String nome,
    String descricao,
    String organizadorNome,
    String codigoConvite,
    OffsetDateTime prazoConfirmacao,
    StatusSala status,
    Integer minimoParticipantes,
    String lembretesDiasAntes,
    OffsetDateTime sorteadoEm,
    Integer numeroRodada,
    long totalConfirmados,
    long totalPendentes,
    Boolean usuarioConfirmado,
    PapelSala meuPapelNaSala,
    boolean podeGerenciar,
    boolean podeExcluir,
    boolean modoTeste,
    boolean prazoEncerrado
) {
    public static SalaResponseDTO valueOf(
        Sala sala,
        boolean incluirCodigoConvite,
        long totalConfirmados,
        long totalPendentes,
        Boolean usuarioConfirmado
    ) {
        return valueOf(
            sala,
            incluirCodigoConvite,
            totalConfirmados,
            totalPendentes,
            usuarioConfirmado,
            incluirCodigoConvite ? PapelSala.ADMIN_SALA : PapelSala.PARTICIPANTE,
            incluirCodigoConvite,
            false
        );
    }

    public static SalaResponseDTO valueOf(
        Sala sala,
        boolean incluirCodigoConvite,
        long totalConfirmados,
        long totalPendentes,
        Boolean usuarioConfirmado,
        PapelSala meuPapelNaSala,
        boolean podeGerenciar
    ) {
        return valueOf(
            sala,
            incluirCodigoConvite,
            totalConfirmados,
            totalPendentes,
            usuarioConfirmado,
            meuPapelNaSala,
            podeGerenciar,
            false
        );
    }

    public static SalaResponseDTO valueOf(
        Sala sala,
        boolean incluirCodigoConvite,
        long totalConfirmados,
        long totalPendentes,
        Boolean usuarioConfirmado,
        PapelSala meuPapelNaSala,
        boolean podeGerenciar,
        boolean podeExcluir
    ) {
        boolean encerrado = sala.getStatus() != StatusSala.ABERTA
            || (sala.getPrazoConfirmacao() != null
                && !sala.getPrazoConfirmacao().isAfter(OffsetDateTime.now(ZoneOffset.UTC)));
        String organizadorNome = sala.getCriadoPor() != null ? sala.getCriadoPor().getNomeCompleto() : null;
        return new SalaResponseDTO(
            sala.getId(),
            sala.getNome(),
            sala.getDescricao(),
            organizadorNome,
            incluirCodigoConvite ? sala.getCodigoConvite() : null,
            sala.getPrazoConfirmacao(),
            sala.getStatus(),
            sala.getMinimoParticipantes(),
            sala.getLembretesDiasAntes(),
            sala.getSorteadoEm(),
            sala.getNumeroRodada(),
            totalConfirmados,
            totalPendentes,
            usuarioConfirmado,
            meuPapelNaSala,
            podeGerenciar,
            podeExcluir,
            sala.isModoTeste(),
            encerrado
        );
    }
}
