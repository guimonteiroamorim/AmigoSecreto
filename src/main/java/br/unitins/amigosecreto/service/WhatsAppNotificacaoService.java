package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusEnvioLembrete;
import br.unitins.amigosecreto.model.TipoLembrete;

public interface WhatsAppNotificacaoService {

    boolean isProvedorAtivo();

    StatusEnvioLembrete enviarMensagem(
        Sala sala,
        String destinatarioEmail,
        String telefoneE164,
        TipoLembrete tipo,
        String mensagem,
        String chaveIdempotencia
    );
}
