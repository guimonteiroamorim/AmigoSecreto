package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.ConfiguracaoLembreteSala;
import br.unitins.amigosecreto.model.ModoEnvioLembrete;
import java.time.OffsetDateTime;

public record ConfiguracaoLembreteResponseDTO(
    Long salaId,
    boolean ativo,
    ModoEnvioLembrete modoEnvio,
    boolean canalWhatsapp,
    boolean canalEmail,
    boolean notificarPendentes,
    boolean notificarConvidadosSemConta,
    boolean notificarConfirmados,
    String diasAntesPrazo,
    String horarioEnvio,
    String mensagemTemplate,
    boolean provedorWhatsappAtivo,
    StatusCanaisLembreteResponseDTO statusCanais,
    OffsetDateTime atualizadoEm
) {
    public static ConfiguracaoLembreteResponseDTO valueOf(
        ConfiguracaoLembreteSala cfg,
        StatusCanaisLembreteResponseDTO statusCanais
    ) {
        return new ConfiguracaoLembreteResponseDTO(
            cfg.getSala().getId(),
            cfg.isAtivo(),
            cfg.getModoEnvio(),
            cfg.isCanalWhatsapp(),
            cfg.isCanalEmail(),
            cfg.isNotificarPendentes(),
            cfg.isNotificarConvidadosSemConta(),
            cfg.isNotificarConfirmados(),
            cfg.getDiasAntesPrazo(),
            cfg.getHorarioEnvio(),
            cfg.getMensagemTemplate(),
            statusCanais.whatsappAutomaticoAtivo(),
            statusCanais,
            cfg.getAtualizadoEm()
        );
    }
}
