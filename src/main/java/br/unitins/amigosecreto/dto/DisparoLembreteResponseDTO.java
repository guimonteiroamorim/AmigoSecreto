package br.unitins.amigosecreto.dto;

import java.util.List;

public record DisparoLembreteResponseDTO(
    Long salaId,
    int totalConvidadosNotificados,
    int totalParticipantesNotificados,
    int totalConfirmadosNotificados,
    int totalWhatsappEnviados,
    int totalWhatsappPendentesManual,
    int totalIgnorados,
    int totalFalhas,
    boolean provedorWhatsappAtivo,
    boolean emailEntregaReal,
    String aviso,
    String detalheErro,
    List<WhatsAppDestinatarioDTO> filaWhatsapp
) {
    public DisparoLembreteResponseDTO(
        Long salaId,
        int totalConvidadosNotificados,
        int totalParticipantesNotificados,
        int totalFalhas
    ) {
        this(
            salaId,
            totalConvidadosNotificados,
            totalParticipantesNotificados,
            0,
            0,
            0,
            0,
            totalFalhas,
            false,
            false,
            null,
            null,
            List.of()
        );
    }
}
