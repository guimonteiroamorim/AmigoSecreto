package br.unitins.amigosecreto.dto;

import java.util.List;

public record ResumoParticipacaoAdminResponseDTO(
    Long salaId,
    String nomeSala,
    long totalConvidados,
    long totalConvidadosPendentesCadastro,
    long totalCadastradosNaSala,
    long totalConfirmados,
    long totalPendentesConfirmacao,
    List<ParticipanteAdminItemDTO> participantes,
    List<ConviteResponseDTO> convitesPendentes,
    String textoGrupoWhatsapp
) {}
