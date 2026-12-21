package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.model.ConviteEmail;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.TipoLembrete;
import br.unitins.amigosecreto.model.Usuario;
import java.util.List;

public interface EmailNotificacaoService {

    void enviarRedefinicaoSenha(String email, String nomeCompleto, String linkRedefinicao);

    boolean enviarLembreteConvite(Sala sala, ConviteEmail convite, String chaveIdempotencia);

    boolean enviarLembreteConfirmacao(Sala sala, ParticipacaoSala participacao, String chaveIdempotencia);

    boolean enviarLembretePersonalizado(
        Sala sala,
        String destinatarioEmail,
        String nomeDestinatario,
        TipoLembrete tipo,
        String assunto,
        String mensagemTexto,
        String chaveIdempotencia
    );

    void enviarAlertaAdminMinimo(Sala sala, List<Usuario> admins, long confirmados, String chaveIdempotenciaBase);
}
