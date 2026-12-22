package br.unitins.amigosecreto.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record HistoricoSalaResponseDTO(
    Long id,
    Long salaOrigemId,
    String nomeSala,
    String descricaoValor,
    String organizadorNome,
    Integer rodada,
    OffsetDateTime dataPrazoSorteio,
    OffsetDateTime dataSorteio,
    Integer totalParticipantes,
    boolean substituida,
    boolean salaExcluida,
    OffsetDateTime salaExcluidaEm,
    List<ParticipanteSnapshotDTO> participantes,
    MeuAmigoSnapshotDTO meuAmigoSecreto
) {
    /**
     * Nunca expoe e-mail, telefone ou quem cada participante tirou.
     */
    public record ParticipanteSnapshotDTO(
        String nome,
        String papel
    ) {}

    /**
     * Exposicoes estritamente restritas a quem o proprio usuario autenticado tirou naquela rodada.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record MeuAmigoSnapshotDTO(
        Long amigoUsuarioId,
        String nome,
        String nomeExibicao,
        String dicas,
        String observacoes,
        boolean fotoDisponivel,
        String fotoUrl
    ) {}
}
