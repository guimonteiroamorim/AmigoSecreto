package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.ConfiguracaoLembreteRequestDTO;
import br.unitins.amigosecreto.dto.ConfiguracaoLembreteResponseDTO;
import br.unitins.amigosecreto.dto.DisparoLembreteRequestDTO;
import br.unitins.amigosecreto.dto.DisparoLembreteResponseDTO;
import br.unitins.amigosecreto.dto.StatusCanaisLembreteResponseDTO;
import br.unitins.amigosecreto.dto.WhatsAppDestinatarioDTO;
import br.unitins.amigosecreto.exception.ConflictException;
import br.unitins.amigosecreto.exception.ValidationException;
import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.CanalLembrete;
import br.unitins.amigosecreto.model.CategoriaDestinatarioLembrete;
import br.unitins.amigosecreto.model.ConfiguracaoLembreteSala;
import br.unitins.amigosecreto.model.ConviteEmail;
import br.unitins.amigosecreto.model.ModoEnvioLembrete;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusEnvioLembrete;
import br.unitins.amigosecreto.model.StatusSala;
import br.unitins.amigosecreto.model.TipoLembrete;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.ConfiguracaoLembreteSalaRepository;
import br.unitins.amigosecreto.repository.ConviteEmailRepository;
import br.unitins.amigosecreto.repository.LogLembreteRepository;
import br.unitins.amigosecreto.repository.ParticipacaoSalaRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.TokenHashUtil;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class LembreteServiceImpl implements LembreteService {

    public static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter FORMATO_PRAZO_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy 'as' HH:mm");

    @Inject
    SalaService salaService;

    @Inject
    SalaRepository salaRepository;

    @Inject
    ConfiguracaoLembreteSalaRepository configuracaoRepository;

    @Inject
    ConviteEmailRepository conviteEmailRepository;

    @Inject
    ParticipacaoSalaRepository participacaoSalaRepository;

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    LogLembreteRepository logLembreteRepository;

    @Inject
    EmailNotificacaoService emailNotificacaoService;

    @Inject
    WhatsAppNotificacaoService whatsAppNotificacaoService;

    @Inject
    AuditoriaService auditoriaService;

    @ConfigProperty(name = "quarkus.mailer.mock", defaultValue = "false")
    boolean mailerMock;

    @ConfigProperty(name = "quarkus.mailer.host", defaultValue = "127.0.0.1")
    String mailerHost;

    @ConfigProperty(name = "quarkus.mailer.port", defaultValue = "1025")
    int mailerPort;

    @ConfigProperty(name = "app.whatsapp.provider", defaultValue = "DISABLED")
    String whatsappProvider;

    @Override
    public StatusCanaisLembreteResponseDTO obterStatusCanais() {
        String host = mailerHost != null ? mailerHost.trim().toLowerCase() : "";
        String modoEmail;
        boolean emailEntregaReal;
        String emailDescricao;

        if (mailerMock) {
            modoEmail = "MOCK_TEST";
            emailEntregaReal = false;
            emailDescricao = "Modo de teste automatizado: os e-mails sao capturados apenas em memoria.";
        } else if (("127.0.0.1".equals(host) || "localhost".equals(host) || "mailpit".equals(host)) && mailerPort == 1025) {
            modoEmail = "MAILPIT_DEV";
            emailEntregaReal = false;
            emailDescricao = "Modo de teste: os e-mails vao para a caixa local (Mailpit em http://localhost:8025), nao para e-mails reais.";
        } else {
            modoEmail = "SMTP_CONFIGURADO";
            emailEntregaReal = true;
            emailDescricao = "SMTP configurado (" + mailerHost + ":" + mailerPort + "): os e-mails sao enviados para caixas reais.";
        }

        boolean waAtivo = whatsAppNotificacaoService.isProvedorAtivo();
        String provWa = whatsappProvider != null ? whatsappProvider.trim().toUpperCase() : "DISABLED";
        String waDescricao = waAtivo
            ? "Provedor automatico de WhatsApp conectado (" + provWa + ")."
            : "WhatsApp automatico nao conectado: use os botoes 'Enviar no WhatsApp' abaixo para abrir a conversa ja com a mensagem pronta.";

        return new StatusCanaisLembreteResponseDTO(
            modoEmail,
            emailEntregaReal,
            emailDescricao,
            provWa,
            waAtivo,
            waDescricao
        );
    }

    @Override
    @Transactional
    public ConfiguracaoLembreteResponseDTO obterConfiguracao(Long salaId) {
        Sala sala = salaService.buscarAtivaOuFalhar(salaId);
        ConfiguracaoLembreteSala cfg = obterOuCriarConfiguracao(sala);
        return ConfiguracaoLembreteResponseDTO.valueOf(cfg, obterStatusCanais());
    }

    @Override
    @Transactional
    public ConfiguracaoLembreteResponseDTO atualizarConfiguracao(
        Long salaId,
        ConfiguracaoLembreteRequestDTO dto,
        Usuario admin
    ) {
        Sala sala = salaService.buscarAtivaOuFalhar(salaId);

        if (dto.ativo() && !dto.canalWhatsapp() && !dto.canalEmail()) {
            throw new ValidationException("canalWhatsapp", "Selecione ao menos um canal (WhatsApp ou E-mail) com lembretes ativos.");
        }
        if (dto.ativo() && !dto.notificarPendentes() && !dto.notificarConvidadosSemConta() && !dto.notificarConfirmados()) {
            throw new ValidationException("notificarPendentes", "Selecione ao menos um publico-alvo para receber lembretes.");
        }

        String diasNormalizados = normalizarDiasAntes(dto.diasAntesPrazo());

        ConfiguracaoLembreteSala cfg = obterOuCriarConfiguracao(sala);
        cfg.setAtivo(dto.ativo());
        cfg.setModoEnvio(dto.modoEnvio());
        cfg.setCanalWhatsapp(dto.canalWhatsapp());
        cfg.setCanalEmail(dto.canalEmail());
        cfg.setNotificarPendentes(dto.notificarPendentes());
        cfg.setNotificarConvidadosSemConta(dto.notificarConvidadosSemConta());
        cfg.setNotificarConfirmados(dto.notificarConfirmados());
        cfg.setDiasAntesPrazo(diasNormalizados);
        cfg.setHorarioEnvio(dto.horarioEnvio().trim());
        String templateLimpo = dto.mensagemTemplate() != null && !dto.mensagemTemplate().isBlank()
            ? dto.mensagemTemplate().trim()
            : null;
        cfg.setMensagemTemplate(templateLimpo);
        cfg.setAtualizadoEm(OffsetDateTime.now(ZoneOffset.UTC));

        // Mantem coluna legada de Sala sincronizada
        sala.setLembretesDiasAntes(diasNormalizados);

        auditoriaService.registrar(
            admin,
            sala,
            AcaoAuditoria.CONFIGURAR_LEMBRETES,
            "Configuracao de lembretes atualizada: ativo=" + dto.ativo()
                + ", modo=" + dto.modoEnvio()
                + ", whatsapp=" + dto.canalWhatsapp()
                + ", email=" + dto.canalEmail()
                + ", dias=" + diasNormalizados
                + ", horario=" + dto.horarioEnvio()
        );

        return ConfiguracaoLembreteResponseDTO.valueOf(cfg, obterStatusCanais());
    }

    @Override
    @Transactional
    public List<WhatsAppDestinatarioDTO> listarFilaWhatsapp(
        Long salaId,
        Set<CategoriaDestinatarioLembrete> publicoAlvo,
        String mensagemPersonalizada
    ) {
        Sala sala = salaService.buscarAtivaOuFalhar(salaId);
        ConfiguracaoLembreteSala cfg = obterOuCriarConfiguracao(sala);
        Set<CategoriaDestinatarioLembrete> categorias = resolverCategorias(publicoAlvo, cfg);
        String template = resolverTemplate(mensagemPersonalizada, cfg.getMensagemTemplate());

        return montarFilaDestinatarios(sala, categorias, template);
    }

    @Override
    public DisparoLembreteResponseDTO dispararManual(Long salaId, Usuario admin) {
        return dispararManual(salaId, null, admin);
    }

    @Override
    public DisparoLembreteResponseDTO dispararManual(Long salaId, DisparoLembreteRequestDTO overrideDto, Usuario admin) {
        record ContextoDisparo(
            Sala sala,
            ConfiguracaoLembreteSala config,
            Set<CategoriaDestinatarioLembrete> categorias,
            boolean usarWhatsapp,
            boolean usarEmail,
            String template,
            List<ConviteEmail> convites,
            List<ParticipacaoSala> pendentes,
            List<ParticipacaoSala> confirmados
        ) {}

        ContextoDisparo ctx = QuarkusTransaction.requiringNew().call(() -> {
            Sala sala = salaService.buscarAtivaOuFalhar(salaId);
            if (sala.getStatus() != StatusSala.ABERTA) {
                throw new ConflictException("Lembretes so podem ser enviados para salas ABERTAS.");
            }
            ConfiguracaoLembreteSala cfg = obterOuCriarConfiguracao(sala);
            if (!cfg.isAtivo()) {
                throw new ConflictException("Os lembretes estao desativados nesta sala. Ative-os na configuracao antes de disparar.");
            }
            if (cfg.getModoEnvio() == ModoEnvioLembrete.AUTOMATICO) {
                throw new ConflictException("Esta sala esta configurada apenas para lembretes automaticos. Altere o modo para Manual ou Ambos para disparar agora.");
            }

            Set<CategoriaDestinatarioLembrete> overrideSet = (overrideDto != null && overrideDto.publicoAlvo() != null && !overrideDto.publicoAlvo().isEmpty())
                ? EnumSet.copyOf(overrideDto.publicoAlvo())
                : null;
            Set<CategoriaDestinatarioLembrete> categorias = resolverCategorias(overrideSet, cfg);
            if (categorias.isEmpty()) {
                throw new ValidationException("publicoAlvo", "Selecione ao menos um grupo de destinatarios.");
            }

            boolean usarWhatsapp = overrideDto != null && overrideDto.canalWhatsapp() != null
                ? overrideDto.canalWhatsapp()
                : cfg.isCanalWhatsapp();
            boolean usarEmail = overrideDto != null && overrideDto.canalEmail() != null
                ? overrideDto.canalEmail()
                : cfg.isCanalEmail();
            if (!usarWhatsapp && !usarEmail) {
                throw new ValidationException("canalWhatsapp", "Selecione ao menos um canal (WhatsApp ou E-mail) para disparar.");
            }

            String template = resolverTemplate(
                overrideDto != null ? overrideDto.mensagemPersonalizada() : null,
                cfg.getMensagemTemplate()
            );

            List<ConviteEmail> convites = categorias.contains(CategoriaDestinatarioLembrete.SEM_CONTA)
                ? conviteEmailRepository.listarPendentesPorSala(salaId)
                : List.of();
            List<ParticipacaoSala> pendentes = categorias.contains(CategoriaDestinatarioLembrete.PENDENTE)
                ? participacaoSalaRepository.listarNaoConfirmadosAtivosPorSala(salaId)
                : List.of();
            List<ParticipacaoSala> confirmados = categorias.contains(CategoriaDestinatarioLembrete.CONFIRMADO)
                ? participacaoSalaRepository.listarConfirmadosAtivosPorSala(salaId)
                : List.of();

            return new ContextoDisparo(sala, cfg, categorias, usarWhatsapp, usarEmail, template, convites, pendentes, confirmados);
        });

        int convidadosEmailOk = 0;
        int pendentesEmailOk = 0;
        int confirmadosEmailOk = 0;
        int whatsappEnviados = 0;
        int whatsappPendentesManual = 0;
        int ignorados = 0;
        int falhas = 0;
        OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);
        List<WhatsAppDestinatarioDTO> filaWhatsapp = new ArrayList<>();

        for (ConviteEmail convite : ctx.convites()) {
            String nome = convite.getNomeSugerido() != null && !convite.getNomeSugerido().isBlank()
                ? convite.getNomeSugerido()
                : "Familiar";
            String msg = renderizarMensagem(ctx.sala(), nome, CategoriaDestinatarioLembrete.SEM_CONTA, ctx.template());
            boolean algumEnvio = false;

            if (ctx.usarEmail()) {
                if (convite.getEmail() == null || convite.getEmail().isBlank()) {
                    ignorados++;
                } else {
                    boolean ok = ctx.template() != null
                        ? emailNotificacaoService.enviarLembretePersonalizado(
                            ctx.sala(), convite.getEmail(), nome, TipoLembrete.CONVITE_CADASTRO,
                            "Convite para o Amigo Secreto: " + ctx.sala().getNome(), msg, null)
                        : emailNotificacaoService.enviarLembreteConvite(ctx.sala(), convite, null);
                    if (ok) {
                        convidadosEmailOk++;
                        algumEnvio = true;
                    } else {
                        falhas++;
                    }
                }
            }
            if (ctx.usarWhatsapp()) {
                filaWhatsapp.add(criarItemFila(nome, convite.getEmail(), convite.getTelefone(), CategoriaDestinatarioLembrete.SEM_CONTA, msg));
                if (convite.getTelefone() == null || convite.getTelefone().isBlank()) {
                    ignorados++;
                } else {
                    StatusEnvioLembrete st = whatsAppNotificacaoService.enviarMensagem(
                        ctx.sala(), convite.getEmail(), convite.getTelefone(), TipoLembrete.CONVITE_CADASTRO, msg, null
                    );
                    if (st == StatusEnvioLembrete.ENVIADO) {
                        whatsappEnviados++;
                        algumEnvio = true;
                    } else if (st == StatusEnvioLembrete.PENDENTE_MANUAL) {
                        whatsappPendentesManual++;
                    } else {
                        falhas++;
                    }
                }
            }
            if (algumEnvio) {
                atualizarUltimoLembreteConvite(convite.getId(), agora);
            }
        }

        for (ParticipacaoSala ps : ctx.pendentes()) {
            Usuario u = ps.getUsuario();
            String msg = renderizarMensagem(ctx.sala(), u.getNomeCompleto(), CategoriaDestinatarioLembrete.PENDENTE, ctx.template());
            boolean algumEnvio = false;

            if (ctx.usarEmail()) {
                if (u.getEmail() == null || u.getEmail().isBlank()) {
                    ignorados++;
                } else {
                    boolean ok = ctx.template() != null
                        ? emailNotificacaoService.enviarLembretePersonalizado(
                            ctx.sala(), u.getEmail(), u.getNomeCompleto(), TipoLembrete.CONFIRMACAO,
                            "Lembrete do Amigo Secreto: " + ctx.sala().getNome(), msg, null)
                        : emailNotificacaoService.enviarLembreteConfirmacao(ctx.sala(), ps, null);
                    if (ok) {
                        pendentesEmailOk++;
                        algumEnvio = true;
                    } else {
                        falhas++;
                    }
                }
            }
            if (ctx.usarWhatsapp()) {
                filaWhatsapp.add(criarItemFila(u.getNomeCompleto(), u.getEmail(), u.getTelefone(), CategoriaDestinatarioLembrete.PENDENTE, msg));
                if (u.getTelefone() == null || u.getTelefone().isBlank()) {
                    ignorados++;
                } else {
                    StatusEnvioLembrete st = whatsAppNotificacaoService.enviarMensagem(
                        ctx.sala(), u.getEmail(), u.getTelefone(), TipoLembrete.CONFIRMACAO, msg, null
                    );
                    if (st == StatusEnvioLembrete.ENVIADO) {
                        whatsappEnviados++;
                        algumEnvio = true;
                    } else if (st == StatusEnvioLembrete.PENDENTE_MANUAL) {
                        whatsappPendentesManual++;
                    } else {
                        falhas++;
                    }
                }
            }
            if (algumEnvio) {
                atualizarUltimoLembreteParticipacao(ps.getId(), agora);
            }
        }

        for (ParticipacaoSala ps : ctx.confirmados()) {
            Usuario u = ps.getUsuario();
            if (u.isContaTeste() || (u.getEmail() != null && u.getEmail().endsWith(".invalid"))) {
                ignorados++;
                continue;
            }
            String msg = renderizarMensagem(ctx.sala(), u.getNomeCompleto(), CategoriaDestinatarioLembrete.CONFIRMADO, ctx.template());
            boolean algumEnvio = false;

            if (ctx.usarEmail()) {
                if (u.getEmail() == null || u.getEmail().isBlank()) {
                    ignorados++;
                } else {
                    boolean ok = emailNotificacaoService.enviarLembretePersonalizado(
                        ctx.sala(), u.getEmail(), u.getNomeCompleto(), TipoLembrete.AVISO_CONFIRMADO,
                        "Aviso do Amigo Secreto: " + ctx.sala().getNome(), msg, null
                    );
                    if (ok) {
                        confirmadosEmailOk++;
                        algumEnvio = true;
                    } else {
                        falhas++;
                    }
                }
            }
            if (ctx.usarWhatsapp()) {
                filaWhatsapp.add(criarItemFila(u.getNomeCompleto(), u.getEmail(), u.getTelefone(), CategoriaDestinatarioLembrete.CONFIRMADO, msg));
                if (u.getTelefone() == null || u.getTelefone().isBlank()) {
                    ignorados++;
                } else {
                    StatusEnvioLembrete st = whatsAppNotificacaoService.enviarMensagem(
                        ctx.sala(), u.getEmail(), u.getTelefone(), TipoLembrete.AVISO_CONFIRMADO, msg, null
                    );
                    if (st == StatusEnvioLembrete.ENVIADO) {
                        whatsappEnviados++;
                        algumEnvio = true;
                    } else if (st == StatusEnvioLembrete.PENDENTE_MANUAL) {
                        whatsappPendentesManual++;
                    } else {
                        falhas++;
                    }
                }
            }
            if (algumEnvio) {
                atualizarUltimoLembreteParticipacao(ps.getId(), agora);
            }
        }

        int totalEmails = convidadosEmailOk + pendentesEmailOk + confirmadosEmailOk;
        int totalWaSent = whatsappEnviados;
        int totalWaManual = whatsappPendentesManual;
        int totalIgn = ignorados;
        int totalFalhas = falhas;
        QuarkusTransaction.requiringNew().run(() -> {
            Sala salaRef = salaRepository.findById(salaId);
            auditoriaService.registrar(
                admin,
                salaRef,
                AcaoAuditoria.DISPARAR_LEMBRETE_MANUAL,
                "Disparo manual: emails=" + totalEmails
                    + ", whatsappEnviados=" + totalWaSent
                    + ", whatsappManual=" + totalWaManual
                    + ", ignorados=" + totalIgn
                    + ", falhas=" + totalFalhas
            );
        });

        StatusCanaisLembreteResponseDTO statusCanais = obterStatusCanais();
        boolean provedorAtivo = statusCanais.whatsappAutomaticoAtivo();
        boolean emailEntregaReal = statusCanais.emailEntregaReal();
        int totalDestinatarios = ctx.convites().size() + ctx.pendentes().size() + ctx.confirmados().size();

        List<String> avisos = new ArrayList<>();
        if (totalDestinatarios == 0) {
            avisos.add("Nenhum destinatario encontrado nos grupos selecionados.");
        } else {
            if (ctx.usarEmail() && totalEmails > 0 && !emailEntregaReal) {
                avisos.add("Modo de teste: os " + totalEmails + " e-mail(s) foram enviados para a caixa local Mailpit (http://localhost:8025), nao para e-mails reais.");
            }
            if (ctx.usarWhatsapp() && !provedorAtivo && totalWaManual > 0) {
                avisos.add("Envio automatico de WhatsApp esta desativado. Use os botoes 'Enviar no WhatsApp' abaixo para abrir a conversa em 1 clique.");
            }
            if (totalEmails == 0 && totalWaSent == 0 && totalWaManual == 0 && totalFalhas == 0) {
                avisos.add("Nenhuma mensagem foi disparada (os destinatarios encontrados estao sem telefone ou e-mail valido).");
            }
        }
        String aviso = avisos.isEmpty() ? null : String.join(" ", avisos);
        String detalheErro = totalFalhas > 0
            ? ("Falha ao enviar " + totalFalhas + " notificacao(oes). Verifique a configuracao de SMTP/WhatsApp nos logs do servidor.")
            : null;

        return new DisparoLembreteResponseDTO(
            salaId,
            convidadosEmailOk,
            pendentesEmailOk,
            confirmadosEmailOk,
            whatsappEnviados,
            whatsappPendentesManual,
            ignorados,
            falhas,
            provedorAtivo,
            emailEntregaReal,
            aviso,
            detalheErro,
            filaWhatsapp
        );
    }

    @Override
    public void processarLembretesAgendados() {
        processarLembretesAgendados(OffsetDateTime.now(ZoneOffset.UTC));
    }

    @Override
    public void processarLembretesAgendados(OffsetDateTime referenciaUtc) {
        OffsetDateTime agora = referenciaUtc != null ? referenciaUtc : OffsetDateTime.now(ZoneOffset.UTC);
        ZonedDateTime agoraSp = agora.atZoneSameInstant(FUSO_BRASIL);
        LocalDate hojeSp = agoraSp.toLocalDate();
        LocalTime horaAtualSp = agoraSp.toLocalTime();

        List<Sala> salasAbertas = QuarkusTransaction.requiringNew().call(
            () -> salaRepository.listarAbertasComPrazoFuturo(agora)
        );

        for (Sala sala : salasAbertas) {
            if (sala.isModoTeste()) {
                continue;
            }
            ConfiguracaoLembreteSala cfg = QuarkusTransaction.requiringNew().call(() -> {
                Sala gerenciada = salaRepository.findAtivaById(sala.getId()).orElse(null);
                return gerenciada != null ? obterOuCriarConfiguracao(gerenciada) : null;
            });
            if (cfg == null || !cfg.isAtivo() || cfg.getModoEnvio() == ModoEnvioLembrete.MANUAL) {
                continue;
            }
            if (!cfg.isCanalEmail() && !cfg.isCanalWhatsapp()) {
                continue;
            }

            LocalTime horarioConfigurado = LocalTime.parse(cfg.getHorarioEnvio());
            if (horaAtualSp.isBefore(horarioConfigurado)) {
                continue;
            }

            LocalDate dataPrazoSp = sala.getPrazoConfirmacao().atZoneSameInstant(FUSO_BRASIL).toLocalDate();
            long diasAtePrazo = ChronoUnit.DAYS.between(hojeSp, dataPrazoSp);
            long horasRestantes = java.time.Duration.between(agora, sala.getPrazoConfirmacao()).toHours();
            List<Integer> janelas = parseJanelasDias(cfg.getDiasAntesPrazo());

            for (int dias : janelas) {
                boolean janelaPorData = (diasAtePrazo == dias);
                boolean janelaPorHoras = (horasRestantes <= dias * 24L && horasRestantes >= Math.max(0L, (dias - 1L) * 24L));
                if (janelaPorData || janelaPorHoras) {
                    processarJanelaDaSala(sala.getId(), cfg, dias, hojeSp, agora);
                }
            }
        }
    }

    @Override
    public void notificarAdminMinimoInsuficiente(Long salaId, long confirmados) {
        record DadosAlerta(Sala sala, List<Usuario> admins) {}
        DadosAlerta dados = QuarkusTransaction.requiringNew().call(() -> {
            Sala sala = salaRepository.findAtivaById(salaId).orElse(null);
            if (sala == null || sala.getStatus() != StatusSala.ABERTA) {
                return null;
            }
            List<Usuario> admins = usuarioRepository.listarAdminsAtivos();
            return new DadosAlerta(sala, admins);
        });
        if (dados == null || dados.admins().isEmpty()) {
            return;
        }
        String chaveBase = "sala:" + salaId + ":alerta-minimo:" + LocalDate.now(ZoneOffset.UTC);
        emailNotificacaoService.enviarAlertaAdminMinimo(dados.sala(), dados.admins(), confirmados, chaveBase);
    }

    private void processarJanelaDaSala(
        Long salaId,
        ConfiguracaoLembreteSala cfg,
        int diasAntes,
        LocalDate dataSp,
        OffsetDateTime agora
    ) {
        record Alvos(
            Sala sala,
            List<ConviteEmail> convites,
            List<ParticipacaoSala> pendentes,
            List<ParticipacaoSala> confirmados
        ) {}

        Alvos alvos = QuarkusTransaction.requiringNew().call(() -> {
            Sala sala = salaRepository.findAtivaById(salaId).orElse(null);
            if (sala == null || sala.getStatus() != StatusSala.ABERTA || !sala.getPrazoConfirmacao().isAfter(agora)) {
                return null;
            }
            return new Alvos(
                sala,
                cfg.isNotificarConvidadosSemConta() ? conviteEmailRepository.listarPendentesPorSala(salaId) : List.of(),
                cfg.isNotificarPendentes() ? participacaoSalaRepository.listarNaoConfirmadosAtivosPorSala(salaId) : List.of(),
                cfg.isNotificarConfirmados() ? participacaoSalaRepository.listarConfirmadosAtivosPorSala(salaId) : List.of()
            );
        });
        if (alvos == null) {
            return;
        }

        String sufixoCiclo = dataSp + ":p:" + alvos.sala().getPrazoConfirmacao().toEpochSecond();
        String template = cfg.getMensagemTemplate();

        for (ConviteEmail convite : alvos.convites()) {
            String nome = convite.getNomeSugerido() != null && !convite.getNomeSugerido().isBlank()
                ? convite.getNomeSugerido()
                : "Familiar";
            String msg = renderizarMensagem(alvos.sala(), nome, CategoriaDestinatarioLembrete.SEM_CONTA, template);
            if (cfg.isCanalEmail()) {
                String chave = montarChaveIdempotencia(salaId, CanalLembrete.EMAIL, convite.getEmail(), diasAntes, sufixoCiclo);
                if (!logLembreteRepository.existsByChaveIdempotencia(chave)) {
                    boolean ok = template != null
                        ? emailNotificacaoService.enviarLembretePersonalizado(
                            alvos.sala(), convite.getEmail(), nome, TipoLembrete.CONVITE_CADASTRO,
                            "Convite para o Amigo Secreto: " + alvos.sala().getNome(), msg, chave)
                        : emailNotificacaoService.enviarLembreteConvite(alvos.sala(), convite, chave);
                    if (ok) {
                        atualizarUltimoLembreteConvite(convite.getId(), agora);
                    }
                }
            }
            if (cfg.isCanalWhatsapp()) {
                String chave = montarChaveIdempotencia(salaId, CanalLembrete.WHATSAPP, convite.getEmail(), diasAntes, sufixoCiclo);
                if (!logLembreteRepository.existsByChaveIdempotencia(chave)) {
                    StatusEnvioLembrete st = whatsAppNotificacaoService.enviarMensagem(
                        alvos.sala(), convite.getEmail(), convite.getTelefone(), TipoLembrete.CONVITE_CADASTRO, msg, chave
                    );
                    if (st == StatusEnvioLembrete.ENVIADO) {
                        atualizarUltimoLembreteConvite(convite.getId(), agora);
                    }
                }
            }
        }

        for (ParticipacaoSala ps : alvos.pendentes()) {
            Usuario u = ps.getUsuario();
            String msg = renderizarMensagem(alvos.sala(), u.getNomeCompleto(), CategoriaDestinatarioLembrete.PENDENTE, template);
            if (cfg.isCanalEmail()) {
                String chave = montarChaveIdempotencia(salaId, CanalLembrete.EMAIL, u.getEmail(), diasAntes, sufixoCiclo);
                if (!logLembreteRepository.existsByChaveIdempotencia(chave)) {
                    boolean ok = template != null
                        ? emailNotificacaoService.enviarLembretePersonalizado(
                            alvos.sala(), u.getEmail(), u.getNomeCompleto(), TipoLembrete.CONFIRMACAO,
                            "Lembrete: confirme sua participacao em " + alvos.sala().getNome(), msg, chave)
                        : emailNotificacaoService.enviarLembreteConfirmacao(alvos.sala(), ps, chave);
                    if (ok) {
                        atualizarUltimoLembreteParticipacao(ps.getId(), agora);
                    }
                }
            }
            if (cfg.isCanalWhatsapp()) {
                String chave = montarChaveIdempotencia(salaId, CanalLembrete.WHATSAPP, u.getEmail(), diasAntes, sufixoCiclo);
                if (!logLembreteRepository.existsByChaveIdempotencia(chave)) {
                    StatusEnvioLembrete st = whatsAppNotificacaoService.enviarMensagem(
                        alvos.sala(), u.getEmail(), u.getTelefone(), TipoLembrete.CONFIRMACAO, msg, chave
                    );
                    if (st == StatusEnvioLembrete.ENVIADO) {
                        atualizarUltimoLembreteParticipacao(ps.getId(), agora);
                    }
                }
            }
        }

        for (ParticipacaoSala ps : alvos.confirmados()) {
            Usuario u = ps.getUsuario();
            String msg = renderizarMensagem(alvos.sala(), u.getNomeCompleto(), CategoriaDestinatarioLembrete.CONFIRMADO, template);
            if (cfg.isCanalEmail()) {
                String chave = montarChaveIdempotencia(salaId, CanalLembrete.EMAIL, u.getEmail(), diasAntes, sufixoCiclo);
                if (!logLembreteRepository.existsByChaveIdempotencia(chave)) {
                    boolean ok = emailNotificacaoService.enviarLembretePersonalizado(
                        alvos.sala(), u.getEmail(), u.getNomeCompleto(), TipoLembrete.AVISO_CONFIRMADO,
                        "Aviso do Amigo Secreto: " + alvos.sala().getNome(), msg, chave
                    );
                    if (ok) {
                        atualizarUltimoLembreteParticipacao(ps.getId(), agora);
                    }
                }
            }
            if (cfg.isCanalWhatsapp()) {
                String chave = montarChaveIdempotencia(salaId, CanalLembrete.WHATSAPP, u.getEmail(), diasAntes, sufixoCiclo);
                if (!logLembreteRepository.existsByChaveIdempotencia(chave)) {
                    StatusEnvioLembrete st = whatsAppNotificacaoService.enviarMensagem(
                        alvos.sala(), u.getEmail(), u.getTelefone(), TipoLembrete.AVISO_CONFIRMADO, msg, chave
                    );
                    if (st == StatusEnvioLembrete.ENVIADO) {
                        atualizarUltimoLembreteParticipacao(ps.getId(), agora);
                    }
                }
            }
        }
    }

    private List<WhatsAppDestinatarioDTO> montarFilaDestinatarios(
        Sala sala,
        Set<CategoriaDestinatarioLembrete> categorias,
        String template
    ) {
        List<WhatsAppDestinatarioDTO> fila = new ArrayList<>();
        if (categorias.contains(CategoriaDestinatarioLembrete.PENDENTE)) {
            for (ParticipacaoSala ps : participacaoSalaRepository.listarNaoConfirmadosAtivosPorSala(sala.getId())) {
                Usuario u = ps.getUsuario();
                String msg = renderizarMensagem(sala, u.getNomeCompleto(), CategoriaDestinatarioLembrete.PENDENTE, template);
                fila.add(criarItemFila(u.getNomeCompleto(), u.getEmail(), u.getTelefone(), CategoriaDestinatarioLembrete.PENDENTE, msg));
            }
        }
        if (categorias.contains(CategoriaDestinatarioLembrete.SEM_CONTA)) {
            for (ConviteEmail c : conviteEmailRepository.listarPendentesPorSala(sala.getId())) {
                String nome = c.getNomeSugerido() != null && !c.getNomeSugerido().isBlank() ? c.getNomeSugerido() : c.getEmail();
                String msg = renderizarMensagem(sala, nome, CategoriaDestinatarioLembrete.SEM_CONTA, template);
                fila.add(criarItemFila(nome, c.getEmail(), c.getTelefone(), CategoriaDestinatarioLembrete.SEM_CONTA, msg));
            }
        }
        if (categorias.contains(CategoriaDestinatarioLembrete.CONFIRMADO)) {
            for (ParticipacaoSala ps : participacaoSalaRepository.listarConfirmadosAtivosPorSala(sala.getId())) {
                Usuario u = ps.getUsuario();
                String msg = renderizarMensagem(sala, u.getNomeCompleto(), CategoriaDestinatarioLembrete.CONFIRMADO, template);
                fila.add(criarItemFila(u.getNomeCompleto(), u.getEmail(), u.getTelefone(), CategoriaDestinatarioLembrete.CONFIRMADO, msg));
            }
        }
        return fila;
    }

    private WhatsAppDestinatarioDTO criarItemFila(
        String nome,
        String email,
        String telefoneE164,
        CategoriaDestinatarioLembrete categoria,
        String mensagemPronta
    ) {
        boolean possuiTelefone = telefoneE164 != null && !telefoneE164.isBlank();
        String link = possuiTelefone ? gerarLinkWhatsapp(telefoneE164, mensagemPronta) : null;
        return new WhatsAppDestinatarioDTO(
            nome,
            email,
            telefoneE164,
            TelefoneUtil.formatar(telefoneE164),
            categoria,
            mensagemPronta,
            link,
            possuiTelefone
        );
    }

    public static String gerarLinkWhatsapp(String telefoneE164, String mensagem) {
        String digitos = TelefoneUtil.paraWaMeDigitos(telefoneE164);
        if (digitos == null || digitos.isBlank()) {
            return null;
        }
        String encoded = URLEncoder.encode(mensagem != null ? mensagem : "", StandardCharsets.UTF_8)
            .replace("+", "%20");
        return "https://wa.me/" + digitos + "?text=" + encoded;
    }

    /**
     * Renderiza mensagem de lembrete suportando apenas variaveis seguras: {nome}, {sala}, {prazo}, {codigo}.
     * Nunca inclui informacoes de sorteio ou pares.
     */
    public static String renderizarMensagem(
        Sala sala,
        String nomeDestinatario,
        CategoriaDestinatarioLembrete categoria,
        String templateCustomizado
    ) {
        String nomeSeguro = (nomeDestinatario != null && !nomeDestinatario.isBlank()) ? nomeDestinatario.trim() : "Familiar";
        String nomeSala = sala.getNome() != null ? sala.getNome() : "Amigo Secreto";
        String prazoStr = sala.getPrazoConfirmacao() != null
            ? sala.getPrazoConfirmacao().atZoneSameInstant(FUSO_BRASIL).format(FORMATO_PRAZO_BR)
            : "";
        String codigo = sala.getCodigoConvite() != null ? sala.getCodigoConvite() : "";

        if (templateCustomizado != null && !templateCustomizado.isBlank()) {
            return templateCustomizado
                .replace("{nome}", nomeSeguro)
                .replace("{sala}", nomeSala)
                .replace("{prazo}", prazoStr)
                .replace("{codigo}", codigo);
        }

        return switch (categoria) {
            case SEM_CONTA -> "Ola, " + nomeSeguro + "! Voce foi convidado(a) para o Amigo Secreto \"" + nomeSala
                + "\". Crie sua conta e entre com o codigo " + codigo + " ate " + prazoStr + " (ao entrar voce ja participa do sorteio!).";
            case PENDENTE -> "Ola, " + nomeSeguro + "! Lembrete do Amigo Secreto \"" + nomeSala
                + "\": o prazo encerra em " + prazoStr + ". Confira sua sala e preencha o que gostaria de ganhar!";
            case CONFIRMADO -> "Ola, " + nomeSeguro + "! Lembrete do Amigo Secreto \"" + nomeSala
                + "\": o prazo encerra em " + prazoStr + ". Aproveite para atualizar seu portfolio de presentes!";
        };
    }

    public static String montarChaveIdempotencia(Long salaId, String email, int diasAntes, String sufixoPrazo) {
        return montarChaveIdempotencia(salaId, CanalLembrete.EMAIL, email, diasAntes, sufixoPrazo);
    }

    public static String montarChaveIdempotencia(
        Long salaId,
        CanalLembrete canal,
        String email,
        int diasAntes,
        String sufixoCiclo
    ) {
        String emailHash = TokenHashUtil.sha256Hex(email.trim().toLowerCase()).substring(0, 16);
        return "sala:" + salaId + ":" + canal.name().toLowerCase() + ":" + emailHash + ":D-" + diasAntes + ":" + sufixoCiclo;
    }

    public static List<Integer> parseJanelasDias(String raw) {
        Set<Integer> dias = new LinkedHashSet<>();
        if (raw == null || raw.isBlank()) {
            return List.of(7, 3, 1);
        }
        for (String part : raw.split(",")) {
            try {
                int v = Integer.parseInt(part.trim());
                if (v >= 1 && v <= 90) {
                    dias.add(v);
                }
            } catch (NumberFormatException ignored) {
                // Ignora token invalido
            }
        }
        return dias.isEmpty() ? List.of(7, 3, 1) : new ArrayList<>(dias);
    }

    private String normalizarDiasAntes(String raw) {
        List<Integer> dias = new ArrayList<>();
        Set<Integer> unicos = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int valor;
            try {
                valor = Integer.parseInt(trimmed);
            } catch (NumberFormatException ex) {
                throw new ValidationException("diasAntesPrazo", "Dias antes do prazo devem ser numeros inteiros positivos (ex.: 7,3,1).");
            }
            if (valor < 1 || valor > 90) {
                throw new ValidationException("diasAntesPrazo", "Cada dia antes do prazo deve estar entre 1 e 90.");
            }
            if (unicos.add(valor)) {
                dias.add(valor);
            }
        }
        if (dias.isEmpty()) {
            throw new ValidationException("diasAntesPrazo", "Informe ao menos um numero de dias antes do prazo.");
        }
        return dias.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private ConfiguracaoLembreteSala obterOuCriarConfiguracao(Sala sala) {
        return configuracaoRepository.findBySalaId(sala.getId()).orElseGet(() -> {
            ConfiguracaoLembreteSala padrao = ConfiguracaoLembreteSala.criarPadrao(sala);
            configuracaoRepository.persist(padrao);
            return padrao;
        });
    }

    private Set<CategoriaDestinatarioLembrete> resolverCategorias(
        Set<CategoriaDestinatarioLembrete> overrideSet,
        ConfiguracaoLembreteSala cfg
    ) {
        if (overrideSet != null && !overrideSet.isEmpty()) {
            return overrideSet;
        }
        EnumSet<CategoriaDestinatarioLembrete> set = EnumSet.noneOf(CategoriaDestinatarioLembrete.class);
        if (cfg.isNotificarPendentes()) {
            set.add(CategoriaDestinatarioLembrete.PENDENTE);
        }
        if (cfg.isNotificarConvidadosSemConta()) {
            set.add(CategoriaDestinatarioLembrete.SEM_CONTA);
        }
        if (cfg.isNotificarConfirmados()) {
            set.add(CategoriaDestinatarioLembrete.CONFIRMADO);
        }
        return set;
    }

    private String resolverTemplate(String overrideMsg, String templateConfig) {
        if (overrideMsg != null && !overrideMsg.isBlank()) {
            return overrideMsg.trim();
        }
        if (templateConfig != null && !templateConfig.isBlank()) {
            return templateConfig.trim();
        }
        return null;
    }

    private void atualizarUltimoLembreteConvite(Long conviteId, OffsetDateTime agora) {
        QuarkusTransaction.requiringNew().run(() -> {
            ConviteEmail c = conviteEmailRepository.findById(conviteId);
            if (c != null) {
                c.setUltimoLembreteEm(agora);
            }
        });
    }

    private void atualizarUltimoLembreteParticipacao(Long participacaoId, OffsetDateTime agora) {
        QuarkusTransaction.requiringNew().run(() -> {
            ParticipacaoSala ps = participacaoSalaRepository.findById(participacaoId);
            if (ps != null) {
                ps.setUltimoLembreteEm(agora);
            }
        });
    }
}
