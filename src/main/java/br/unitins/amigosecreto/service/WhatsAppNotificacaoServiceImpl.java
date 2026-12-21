package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.model.CanalLembrete;
import br.unitins.amigosecreto.model.LogLembrete;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusEnvioLembrete;
import br.unitins.amigosecreto.model.TipoLembrete;
import br.unitins.amigosecreto.repository.LogLembreteRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import tools.jackson.databind.ObjectMapper;

/**
 * Integracao configuravel para disparo automatico de WhatsApp.
 * Por padrao (APP_WHATSAPP_PROVIDER=DISABLED), nao finge envio automatico:
 * registra PENDENTE_MANUAL e orienta uso dos links wa.me no painel do organizador.
 */
@ApplicationScoped
public class WhatsAppNotificacaoServiceImpl implements WhatsAppNotificacaoService {

    private static final Logger LOG = Logger.getLogger(WhatsAppNotificacaoServiceImpl.class);

    @Inject
    LogLembreteRepository logLembreteRepository;

    @Inject
    SalaRepository salaRepository;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "app.whatsapp.provider", defaultValue = "DISABLED")
    String provider;

    @ConfigProperty(name = "app.whatsapp.webhook-url")
    Optional<String> webhookUrl;

    @ConfigProperty(name = "app.whatsapp.webhook-token")
    Optional<String> webhookToken;

    @ConfigProperty(name = "app.whatsapp.timeout-ms", defaultValue = "8000")
    long timeoutMs;

    @Override
    public boolean isProvedorAtivo() {
        return "WEBHOOK".equalsIgnoreCase(provider != null ? provider.trim() : "")
            && webhookUrl.isPresent()
            && !webhookUrl.get().isBlank();
    }

    @Override
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public StatusEnvioLembrete enviarMensagem(
        Sala sala,
        String destinatarioEmail,
        String telefoneE164,
        TipoLembrete tipo,
        String mensagem,
        String chaveIdempotencia
    ) {
        if (chaveIdempotencia != null && logLembreteRepository.existsByChaveIdempotencia(chaveIdempotencia)) {
            return StatusEnvioLembrete.PENDENTE_MANUAL;
        }
        Sala salaRef = salaRepository.findById(sala.getId());
        if (salaRef == null) {
            return StatusEnvioLembrete.FALHA;
        }

        StatusEnvioLembrete status;
        String detalhe = null;

        if (telefoneE164 == null || telefoneE164.isBlank()) {
            status = StatusEnvioLembrete.PENDENTE_MANUAL;
            detalhe = "Destinatario sem telefone WhatsApp cadastrado.";
        } else if (!isProvedorAtivo()) {
            status = StatusEnvioLembrete.PENDENTE_MANUAL;
            detalhe = "Provedor automatico WhatsApp desativado (APP_WHATSAPP_PROVIDER=DISABLED); utilize a fila wa.me no painel.";
            LOG.infof("WhatsApp automatico desativado (sala=%d, tipo=%s); registrado como PENDENTE_MANUAL.", sala.getId(), tipo);
        } else {
            try {
                String jsonBody = objectMapper.writeValueAsString(Map.of(
                    "salaId", sala.getId(),
                    "telefone", telefoneE164,
                    "tipo", tipo.name(),
                    "mensagem", mensagem
                ));
                HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofMillis(Math.max(1000L, timeoutMs)))
                    .build();
                HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(webhookUrl.get().trim()))
                    .timeout(Duration.ofMillis(Math.max(1000L, timeoutMs)))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody));

                if (webhookToken.isPresent() && !webhookToken.get().isBlank()) {
                    reqBuilder.header("Authorization", "Bearer " + webhookToken.get().trim());
                }

                HttpResponse<Void> response = client.send(reqBuilder.build(), HttpResponse.BodyHandlers.discarding());
                if (response.statusCode() >= 200 && response.statusCode() < 300) {
                    status = StatusEnvioLembrete.ENVIADO;
                } else {
                    status = StatusEnvioLembrete.FALHA;
                    detalhe = "Webhook WhatsApp retornou HTTP " + response.statusCode();
                    LOG.warnf("Falha no webhook WhatsApp (sala=%d, HTTP %d).", sala.getId(), response.statusCode());
                }
            } catch (Exception ex) {
                status = StatusEnvioLembrete.FALHA;
                detalhe = ex.getClass().getSimpleName() + ": falha ao chamar webhook WhatsApp";
                LOG.warnf("Erro ao enviar WhatsApp via webhook (sala=%d, erro=%s).", sala.getId(), ex.getClass().getSimpleName());
            }
        }

        LogLembrete log = new LogLembrete();
        log.setSala(salaRef);
        log.setDestinatarioEmail(destinatarioEmail != null ? destinatarioEmail : "sem-email");
        log.setCanal(CanalLembrete.WHATSAPP);
        log.setDestinatarioTelefone(telefoneE164);
        log.setTipo(tipo);
        log.setChaveIdempotencia(chaveIdempotencia);
        log.setStatusEnvio(status);
        log.setEnviadoEm(OffsetDateTime.now(ZoneOffset.UTC));
        log.setDetalheErro(detalhe);
        logLembreteRepository.persist(log);

        return status;
    }
}
