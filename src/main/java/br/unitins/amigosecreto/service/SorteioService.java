package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.ExecutarSorteioRequestDTO;
import br.unitins.amigosecreto.dto.MeuSorteioResponseDTO;
import br.unitins.amigosecreto.dto.RefazerSorteioRequestDTO;
import br.unitins.amigosecreto.dto.SorteioAdminTodosResponseDTO;
import br.unitins.amigosecreto.model.Usuario;

public interface SorteioService {

    enum ResultadoExecucaoAgendada {
        EXECUTADO,
        JA_PROCESSADO,
        MINIMO_NAO_ATINGIDO
    }

    record StatusExecucaoAgendada(ResultadoExecucaoAgendada resultado, long confirmados) {}

    StatusExecucaoAgendada executarSeVencido(Long salaId);

    SorteioAdminTodosResponseDTO executarManual(Long salaId, ExecutarSorteioRequestDTO dto, Usuario admin);

    SorteioAdminTodosResponseDTO refazer(Long salaId, RefazerSorteioRequestDTO dto, Usuario admin);

    MeuSorteioResponseDTO consultarMeuSorteio(Long salaId, Usuario usuario);

    MeuSorteioResponseDTO revelarMeuSorteio(Long salaId, Usuario usuario);

    SorteioAdminTodosResponseDTO consultarTodosAdmin(Long salaId, Integer rodada, Usuario admin);
}
