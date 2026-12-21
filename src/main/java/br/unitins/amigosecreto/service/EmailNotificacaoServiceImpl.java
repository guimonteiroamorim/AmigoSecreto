package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.model.CanalLembrete;
import br.unitins.amigosecreto.model.ConviteEmail;
import br.unitins.amigosecreto.model.LogLembrete;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusEnvioLembrete;
import br.unitins.amigosecreto.model.TipoLembrete;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.LogLembreteRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.security.TokenHashUtil;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.Mailer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class EmailNotificacaoServiceImpl implements EmailNotificacaoService {

    private static final Logger LOG = Logger.getLogger(EmailNotificacaoServiceImpl.class);
    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'as' HH:mm 'UTC'");

    @Inject
    Mailer mailer;

    @Inject
    LogLembreteRepository logLembreteRepository;

    @Inject
    SalaRepository salaRepository;

    @ConfigProperty(name = "app.frontend.url", defaultValue = "http://localhost:4200")
    String frontendUrl;

    @Override
    public void enviarRedefinicaoSenha(String email, String nomeCompleto, String linkRedefinicao) {
        String nomeSeguro = escaparHtml(nomeCompleto != null ? nomeCompleto : "Familiar");
        String linkSeguro = escaparHtml(linkRedefinicao);
        String assunto = "Redefinicao de senha - Amigo Secreto em Familia";
        String texto = "Ola, " + (nomeCompleto != null ? nomeCompleto : "Familiar") + ".\n\n"
            + "Recebemos uma solicitacao para redefinir sua senha no Sistema de Amigo Secreto em Familia.\n"
            + "Acesse o link abaixo para escolher uma nova senha:\n"
            + linkRedefinicao + "\n\n"
            + "Se voce nao solicitou esta alteracao, ignore este e-mail.";
        String html = "<p>Ola, <strong>" + nomeSeguro + "</strong>.</p>"
            + "<p>Recebemos uma solicitacao para redefinir sua senha no Sistema de Amigo Secreto em Familia.</p>"
            + "<p><a href=\"" + linkSeguro + "\">Clique aqui para redefinir sua senha</a></p>"
            + "<p>Se voce nao solicitou esta alteracao, ignore este e-mail.</p>";
        try {
            mailer.send(Mail.withText(email, assunto, texto).setHtml(html));
        } catch (Exception ex) {
            // Nunca logar link/token bruto
            LOG.error("Falha ao enviar e-mail de redefinicao de senha.");
        }
    }

    @Override
    public boolean enviarLembreteConvite(Sala sala, ConviteEmail convite, String chaveIdempotencia) {
        String nome = convite.getNomeSugerido() != null && !convite.getNomeSugerido().isBlank()
            ? convite.getNomeSugerido()
            : "Familiar";
        String prazo = sala.getPrazoConfirmacao().withOffsetSameInstant(ZoneOffset.UTC).format(FORMATO_DATA);
        String linkCadastro = normalizarFrontendUrl() + "/cadastro";
        String assunto = "Convite para o Amigo Secreto: " + sala.getNome();
        String texto = "Ola, " + nome + "!\n\n"
            + "Voce foi convidado(a) para a sala \"" + sala.getNome() + "\" do Amigo Secreto em Familia.\n"
            + "Crie sua conta em " + linkCadastro + " e informe o codigo da sala (" + sala.getCodigoConvite()
            + ") para confirmar sua participacao ate " + prazo + ".";
        String html = "<p>Ola, <strong>" + escaparHtml(nome) + "</strong>!</p>"
            + "<p>Voce foi convidado(a) para a sala <strong>" + escaparHtml(sala.getNome()) + "</strong>.</p>"
            + "<p>Cadastre-se em <a href=\"" + escaparHtml(linkCadastro) + "\">" + escaparHtml(linkCadastro)
            + "</a>, informe o codigo <code>" + escaparHtml(sala.getCodigoConvite())
            + "</code> e confirme sua participacao ate <strong>" + escaparHtml(prazo) + "</strong>.</p>";

        return enviarERegistrar(sala.getId(), convite.getEmail(), TipoLembrete.CONVITE_CADASTRO, chaveIdempotencia, assunto, texto, html);
    }

    @Override
    public boolean enviarLembreteConfirmacao(Sala sala, ParticipacaoSala participacao, String chaveIdempotencia) {
        Usuario u = participacao.getUsuario();
        String prazo = sala.getPrazoConfirmacao().withOffsetSameInstant(ZoneOffset.UTC).format(FORMATO_DATA);
        String linkSala = normalizarFrontendUrl() + "/salas/" + sala.getId();
        String assunto = "Lembrete: confirme sua participacao em " + sala.getNome();
        String texto = "Ola, " + u.getNomeCompleto() + "!\n\n"
            + "Sua participacao na sala \"" + sala.getNome() + "\" ainda esta pendente de confirmacao.\n"
            + "Acesse " + linkSala + " e confirme com 1 clique ate " + prazo + ".";
        String html = "<p>Ola, <strong>" + escaparHtml(u.getNomeCompleto()) + "</strong>!</p>"
            + "<p>Sua participacao na sala <strong>" + escaparHtml(sala.getNome())
            + "</strong> ainda esta pendente.</p>"
            + "<p><a href=\"" + escaparHtml(linkSala) + "\">Confirmar participacao agora</a> (prazo: "
            + escaparHtml(prazo) + ").</p>";

        return enviarERegistrar(sala.getId(), u.getEmail(), TipoLembrete.CONFIRMACAO, chaveIdempotencia, assunto, texto, html);
    }

    @Override
    public boolean enviarLembretePersonalizado(
        Sala sala,
        String destinatarioEmail,
        String nomeDestinatario,
        TipoLembrete tipo,
        String assunto,
        String mensagemTexto,
        String chaveIdempotencia
    ) {
        String html = "<p>" + escaparHtml(mensagemTexto).replace("\n", "<br>") + "</p>";
        return enviarERegistrar(sala.getId(), destinatarioEmail, tipo, chaveIdempotencia, assunto, mensagemTexto, html);
    }

    @Override
    public void enviarAlertaAdminMinimo(Sala sala, List<Usuario> admins, long confirmados, String chaveIdempotenciaBase) {
        String assunto = "Alerta: minimo de participantes nao atingido em " + sala.getNome();
        String texto = "O prazo da sala \"" + sala.getNome() + "\" foi atingido com apenas " + confirmados
            + " participante(s) confirmado(s), abaixo do minimo configurado (" + sala.getMinimoParticipantes() + ").\n"
            + "A sala permanece ABERTA. Voce pode estender o prazo no painel administrativo.";
        String html = "<p>O prazo da sala <strong>" + escaparHtml(sala.getNome())
            + "</strong> foi atingido com apenas <strong>" + confirmados
            + "</strong> participante(s) confirmado(s), abaixo do minimo configurado (" + sala.getMinimoParticipantes()
            + ").</p><p>A sala permanece ABERTA para voce alterar o prazo ou aguardar mais confirmacoes.</p>";

        for (Usuario admin : admins) {
            String chave = chaveIdempotenciaBase + ":" + TokenHashUtil.sha256Hex(admin.getEmail()).substring(0, 16);
            if (!logLembreteRepository.existsByChaveIdempotencia(chave)) {
                enviarERegistrar(sala.getId(), admin.getEmail(), TipoLembrete.ALERTA_ADMIN_MINIMO, chave, assunto, texto, html);
            }
        }
    }

    /**
     * Observa o evento de sorteio concluido/refeito SOMENTE apos o commit da transacao no banco.
     * Nunca revela o nome sorteado no corpo do e-mail e nunca faz rollback do sorteio se o SMTP falhar.
     */
    public void aoConcluirSorteio(@Observes(during = TransactionPhase.AFTER_SUCCESS) SorteioConcluidoEvent event) {
        TipoLembrete tipo = event.refeito() ? TipoLembrete.SORTEIO_REFEITO : TipoLembrete.SORTEIO_CONCLUIDO;
        String linkSala = normalizarFrontendUrl() + "/salas/" + event.salaId();
        String assunto = event.refeito()
            ? "Sorteio atualizado: " + event.nomeSala()
            : "Sorteio realizado: " + event.nomeSala();

        for (SorteioConcluidoEvent.DestinatarioSorteio dest : event.destinatarios()) {
            String nome = dest.nomeCompleto() != null ? dest.nomeCompleto() : "Familiar";
            String texto = event.refeito()
                ? "Ola, " + nome + "!\n\nO sorteio da sala \"" + event.nomeSala()
                    + "\" foi refeito pelo organizador (rodada " + event.rodada() + ").\n"
                    + "Acesse o sistema em " + linkSala + " para consultar seu novo amigo secreto."
                : "Ola, " + nome + "!\n\nO sorteio da sala \"" + event.nomeSala() + "\" foi realizado!\n"
                    + "Acesse o sistema em " + linkSala + " para descobrir quem voce tirou e ver o portfolio de presentes.";
            String html = event.refeito()
                ? "<p>Ola, <strong>" + escaparHtml(nome) + "</strong>!</p>"
                    + "<p>O sorteio da sala <strong>" + escaparHtml(event.nomeSala())
                    + "</strong> foi atualizado (rodada " + event.rodada() + ").</p>"
                    + "<p><a href=\"" + escaparHtml(linkSala) + "\">Entrar no sistema para consultar seu novo amigo secreto</a>.</p>"
                : "<p>Ola, <strong>" + escaparHtml(nome) + "</strong>!</p>"
                    + "<p>O sorteio da sala <strong>" + escaparHtml(event.nomeSala()) + "</strong> foi concluido!</p>"
                    + "<p><a href=\"" + escaparHtml(linkSala) + "\">Entrar no sistema para ver quem voce tirou</a>.</p>";

            String chave = "sala:" + event.salaId()
                + ":rodada:" + event.rodada()
                + ":" + tipo.name()
                + ":" + TokenHashUtil.sha256Hex(dest.email()).substring(0, 16);

            enviarERegistrar(event.salaId(), dest.email(), tipo, chave, assunto, texto, html);
        }
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    protected boolean enviarERegistrar(
        Long salaId,
        String destinatarioEmail,
        TipoLembrete tipo,
        String chaveIdempotencia,
        String assunto,
        String texto,
        String html
    ) {
        if (chaveIdempotencia != null && logLembreteRepository.existsByChaveIdempotencia(chaveIdempotencia)) {
            return false;
        }
        Sala salaRef = salaRepository.findById(salaId);
        if (salaRef == null) {
            return false;
        }

        StatusEnvioLembrete status = StatusEnvioLembrete.ENVIADO;
        String detalheErro = null;
        try {
            mailer.send(Mail.withText(destinatarioEmail, assunto, texto).setHtml(html));
        } catch (Exception ex) {
            status = StatusEnvioLembrete.FALHA;
            detalheErro = truncarErro(ex.getClass().getSimpleName() + ": falha no envio SMTP");
            LOG.warnf("Falha ao enviar e-mail do tipo %s na sala %d.", tipo, salaId);
        }

        LogLembrete log = new LogLembrete();
        log.setSala(salaRef);
        log.setDestinatarioEmail(destinatarioEmail);
        log.setCanal(CanalLembrete.EMAIL);
        log.setTipo(tipo);
        log.setChaveIdempotencia(chaveIdempotencia);
        log.setStatusEnvio(status);
        log.setEnviadoEm(OffsetDateTime.now(ZoneOffset.UTC));
        log.setDetalheErro(detalheErro);
        logLembreteRepository.persist(log);
        return status == StatusEnvioLembrete.ENVIADO;
    }

    public static String escaparHtml(String input) {
        if (input == null) {
            return "";
        }
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;");
    }

    private String normalizarFrontendUrl() {
        if (frontendUrl == null || frontendUrl.isBlank()) {
            return "http://localhost:4200";
        }
        return frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
    }

    private String truncarErro(String msg) {
        if (msg == null) {
            return null;
        }
        return msg.length() <= 500 ? msg : msg.substring(0, 500);
    }
}
