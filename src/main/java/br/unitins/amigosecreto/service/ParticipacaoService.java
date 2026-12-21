package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.ParticipacaoResponseDTO;
import br.unitins.amigosecreto.dto.ResumoParticipacaoAdminResponseDTO;
import br.unitins.amigosecreto.model.Usuario;

public interface ParticipacaoService {

    ParticipacaoResponseDTO confirmar(Long salaId, Usuario usuario);

    ParticipacaoResponseDTO cancelarConfirmacao(Long salaId, Usuario usuario);

    void sairDaSala(Long salaId, Usuario usuario);

    ResumoParticipacaoAdminResponseDTO obterResumoAdmin(Long salaId);

    void inativarParticipante(Long salaId, Long usuarioId, Usuario admin);
}
