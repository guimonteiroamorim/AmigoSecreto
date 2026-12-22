package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.HistoricoSalaResponseDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.SorteioPar;
import br.unitins.amigosecreto.model.Usuario;
import java.time.OffsetDateTime;
import java.util.List;

public interface HistoricoService {

    void registrarSnapshotSorteio(Sala sala, int rodada, OffsetDateTime dataSorteio, List<SorteioPar> pares);

    void marcarSalaExcluida(Long salaId);

    PageResponse<HistoricoSalaResponseDTO> listarMeuHistorico(
        Usuario usuario,
        boolean incluirSubstituidas,
        int page,
        int pageSize
    );

    ArmazenamentoFotoService.ConteudoFoto baixarFotoMeuAmigo(Long historicoId, Usuario usuario);
}
