package br.unitins.amigosecreto.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import br.unitins.amigosecreto.dto.AlterarPrazoRequestDTO;
import br.unitins.amigosecreto.dto.ConfiguracaoLembreteRequestDTO;
import br.unitins.amigosecreto.dto.ConviteItemRequestDTO;
import br.unitins.amigosecreto.dto.ConvitesLoteRequestDTO;
import br.unitins.amigosecreto.dto.EntrarSalaRequestDTO;
import br.unitins.amigosecreto.dto.RefazerSorteioRequestDTO;
import br.unitins.amigosecreto.dto.SalaRequestDTO;
import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.ModoEnvioLembrete;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.SorteioPar;
import br.unitins.amigosecreto.model.StatusSala;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.AuditoriaEventoRepository;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.repository.SorteioParRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.LoginRateLimitService;
import br.unitins.amigosecreto.service.LembreteService;
import br.unitins.amigosecreto.service.SorteioService;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class SalaSorteioFluxoIntegrationTest {

    private static final String ADMIN_KC = "kc-admin-fluxo";
    private static final String P1_KC = "kc-p1-fluxo";
    private static final String P2_KC = "kc-p2-fluxo";
    private static final String P3_KC = "kc-p3-fluxo";
    private static final String P4_NAO_CONFIRMADO_KC = "kc-p4-fluxo";

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    SalaRepository salaRepository;

    @Inject
    SorteioParRepository sorteioParRepository;

    @Inject
    AuditoriaEventoRepository auditoriaEventoRepository;

    @Inject
    SorteioService sorteioService;

    @Inject
    LembreteService lembreteService;

    @Inject
    LoginRateLimitService rateLimitService;

    @Inject
    MockMailbox mockMailbox;

    @BeforeEach
    void prepararUsuariosBase() {
        rateLimitService.limparTudo();
        mockMailbox.clear();
        garantirUsuario(ADMIN_KC, "Admin Organizador", "admin.fluxo@familia.local", PapelUsuario.ADMIN);
        garantirUsuario(P1_KC, "Familiar Um", "p1.fluxo@familia.local", PapelUsuario.PARTICIPANTE);
        garantirUsuario(P2_KC, "Familiar Dois", "p2.fluxo@familia.local", PapelUsuario.PARTICIPANTE);
        garantirUsuario(P3_KC, "Familiar Tres", "p3.fluxo@familia.local", PapelUsuario.PARTICIPANTE);
        garantirUsuario(P4_NAO_CONFIRMADO_KC, "Familiar Pendente", "p4.fluxo@familia.local", PapelUsuario.PARTICIPANTE);
    }

    @Test
    @TestSecurity(user = P1_KC, roles = "PARTICIPANTE")
    void participantePodeCriarEGerenciarPropriaSalaMasRecebe403EmSalaAlheiaEUsuariosGlobais() {
        // Cria uma sala pertencente ao ADMIN para testar isolamento
        Long salaDoAdmin = QuarkusTransaction.requiringNew().call(() -> {
            Usuario admin = usuarioRepository.findByKeycloakId(ADMIN_KC).orElseThrow();
            Sala s = new Sala();
            s.setNome("Sala Exclusiva Admin " + UUID.randomUUID().toString().substring(0, 5));
            s.setCodigoConvite(br.unitins.amigosecreto.security.TokenHashUtil.gerarCodigoConvite());
            s.setPrazoConfirmacao(OffsetDateTime.now(ZoneOffset.UTC).plusDays(5));
            s.setStatus(StatusSala.ABERTA);
            s.setCriadoPor(admin);
            salaRepository.persist(s);
            return s.getId();
        });

        // 1. Participante comum PODE criar sala e vira ADMIN_SALA confirmado automaticamente
        Long minhaSalaId = given()
            .contentType(ContentType.JSON)
            .body(new SalaRequestDTO("Sala do Participante", "Desc", OffsetDateTime.now(ZoneOffset.UTC).plusDays(5), 3, "7,3,1"))
            .when()
            .post("/api/salas")
            .then()
            .statusCode(201)
            .body("meuPapelNaSala", equalTo("ADMIN_SALA"))
            .body("podeGerenciar", equalTo(true))
            .body("usuarioConfirmado", equalTo(true))
            .body("totalConfirmados", equalTo(1))
            .extract()
            .jsonPath()
            .getLong("id");

        // 2. Pode gerenciar a PROPRIA sala (200)
        given()
            .contentType(ContentType.JSON)
            .body(new AlterarPrazoRequestDTO(OffsetDateTime.now(ZoneOffset.UTC).plusDays(8)))
            .when()
            .patch("/api/salas/{id}/prazo", minhaSalaId)
            .then()
            .statusCode(200);

        given()
            .when()
            .get("/api/salas/{id}/participacao/admin/resumo", minhaSalaId)
            .then()
            .statusCode(200)
            .body("totalConfirmados", equalTo(1));

        // 3. Recebe 403 ao tentar gerenciar sala de OUTRA pessoa
        given()
            .contentType(ContentType.JSON)
            .body(new AlterarPrazoRequestDTO(OffsetDateTime.now(ZoneOffset.UTC).plusDays(10)))
            .when()
            .patch("/api/salas/{id}/prazo", salaDoAdmin)
            .then()
            .statusCode(403)
            .contentType(containsString("application/problem+json"));

        given()
            .when()
            .get("/api/salas/{id}/sorteio/admin/todos", salaDoAdmin)
            .then()
            .statusCode(403);

        given()
            .when()
            .get("/api/salas/{id}/participacao/admin/resumo", salaDoAdmin)
            .then()
            .statusCode(403);

        // 4. Recebe 403 nas rotas globais de usuarios (/api/admin/usuarios)
        given()
            .when()
            .get("/api/admin/usuarios")
            .then()
            .statusCode(403);
    }

    @Test
    @TestSecurity(user = ADMIN_KC, roles = "ADMIN")
    void fluxoCompletoSalaPrazoLembretesSorteioConcorrenteAdminTodosERefazer() throws Exception {
        // 1. Admin cria sala
        var salaResp = given()
            .contentType(ContentType.JSON)
            .body(new SalaRequestDTO(
                "Natal Familia " + UUID.randomUUID().toString().substring(0, 5),
                "Amigo secreto anual",
                OffsetDateTime.now(ZoneOffset.UTC).plusDays(3),
                3,
                "7,3,1"
            ))
            .when()
            .post("/api/salas")
            .then()
            .statusCode(201)
            .body("status", equalTo("ABERTA"))
            .body("codigoConvite", notNullValue())
            .extract();

        Long salaId = salaResp.jsonPath().getLong("id");
        String codigoConvite = salaResp.jsonPath().getString("codigoConvite");

        // 2. Admin altera prazo (auditoria registrada)
        given()
            .contentType(ContentType.JSON)
            .body(new AlterarPrazoRequestDTO(OffsetDateTime.now(ZoneOffset.UTC).plusDays(7)))
            .when()
            .patch("/api/salas/{id}/prazo", salaId)
            .then()
            .statusCode(200);

        assertTrue(auditoriaEventoRepository.listarPorSala(salaId, 0, 10).stream()
            .anyMatch(e -> e.getAcao() == AcaoAuditoria.ALTERAR_PRAZO));

        // 3. Admin adiciona convite de familiar sem conta
        given()
            .contentType(ContentType.JSON)
            .body(new ConvitesLoteRequestDTO(List.of(
                new ConviteItemRequestDTO("tio.semconta@familia.local", "Tio Roberto")
            )))
            .when()
            .post("/api/salas/{id}/convites", salaId)
            .then()
            .statusCode(201)
            .body("$", hasSize(1));

        // 4. Participantes entram na sala; 3 confirmam e 1 fica pendente
        entrarEConfirmar(salaId, codigoConvite, P1_KC, true);
        entrarEConfirmar(salaId, codigoConvite, P2_KC, true);
        entrarEConfirmar(salaId, codigoConvite, P3_KC, true);
        entrarEConfirmar(salaId, codigoConvite, P4_NAO_CONFIRMADO_KC, false);

        // 5. Habilita canal E-mail para este fluxo e dispara lembrete seletivo:
        // tio sem conta e P4 pendente recebem; P1/P2/P3 confirmados NAO recebem
        given()
            .contentType(ContentType.JSON)
            .body(new ConfiguracaoLembreteRequestDTO(
                true, ModoEnvioLembrete.AMBOS, true, true, true, true, false, "7,3,1", "00:00", null
            ))
            .when()
            .put("/api/salas/{id}/lembretes/configuracao", salaId)
            .then()
            .statusCode(200);

        mockMailbox.clear();
        given()
            .contentType(ContentType.JSON)
            .body("{}")
            .when()
            .post("/api/salas/{id}/lembretes/disparar", salaId)
            .then()
            .statusCode(200)
            .body("totalConvidadosNotificados", equalTo(1))
            .body("totalParticipantesNotificados", equalTo(1));

        assertEquals(1, mockMailbox.getMailsSentTo("tio.semconta@familia.local").size());
        assertEquals(1, mockMailbox.getMailsSentTo("p4.fluxo@familia.local").size());
        assertEquals(0, mockMailbox.getMailsSentTo("p1.fluxo@familia.local").size());
        assertEquals(0, mockMailbox.getMailsSentTo("p2.fluxo@familia.local").size());
        assertEquals(0, mockMailbox.getMailsSentTo("p3.fluxo@familia.local").size());

        // 6. Idempotencia de lembretes agendados (executar duas vezes na mesma janela envia apenas uma vez)
        mockMailbox.clear();
        QuarkusTransaction.requiringNew().run(() -> {
            Sala s = salaRepository.findById(salaId);
            s.setPrazoConfirmacao(OffsetDateTime.now(ZoneOffset.UTC).plusHours(20)); // Janela D-1
        });
        lembreteService.processarLembretesAgendados();
        int enviadosPrimeiraVez = mockMailbox.getTotalMessagesSent();
        lembreteService.processarLembretesAgendados();
        assertEquals(enviadosPrimeiraVez, mockMailbox.getTotalMessagesSent(), "Idempotencia deve impedir envio duplicado");
        assertTrue(enviadosPrimeiraVez >= 2);

        // 7. Vence o prazo e dispara execucao concorrente dupla de executarSeVencido
        mockMailbox.clear();
        QuarkusTransaction.requiringNew().run(() -> {
            Sala s = salaRepository.findById(salaId);
            s.setPrazoConfirmacao(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1));
        });

        ExecutorService pool = Executors.newFixedThreadPool(3);
        Callable<SorteioService.ResultadoExecucaoAgendada> tarefa =
            () -> sorteioService.executarSeVencido(salaId).resultado();
        Future<SorteioService.ResultadoExecucaoAgendada> f1 = pool.submit(tarefa);
        Future<SorteioService.ResultadoExecucaoAgendada> f2 = pool.submit(tarefa);
        Future<SorteioService.ResultadoExecucaoAgendada> f3 = pool.submit(tarefa);
        pool.shutdown();

        List<SorteioService.ResultadoExecucaoAgendada> resultados = List.of(f1.get(), f2.get(), f3.get());
        long executados = resultados.stream()
            .filter(r -> r == SorteioService.ResultadoExecucaoAgendada.EXECUTADO)
            .count();
        assertEquals(1L, executados, "Exatamente uma thread deve executar o sorteio; demais sao idempotentes");

        Sala salaSorteada = salaRepository.findById(salaId);
        assertEquals(StatusSala.SORTEADA, salaSorteada.getStatus());
        assertEquals(1, salaSorteada.getNumeroRodada());
        // Criador (ADMIN_KC) + P1 + P2 + P3 = 4 participantes confirmados automaticamente
        assertEquals(4, sorteioParRepository.listarAtivosPorSala(salaId).size());

        // E-mails pos-sorteio enviados para os 4 confirmados sem revelar nomes sorteados
        assertEquals(4, mockMailbox.getTotalMessagesSent());
        for (Mail mail : mockMailbox.getMailsSentTo("p1.fluxo@familia.local")) {
            assertFalse(mail.getText().contains("Familiar Dois"));
            assertFalse(mail.getText().contains("Familiar Tres"));
        }

        // 8. Admin visualiza TODOS os sorteios (quem tirou quem) e registra auditoria
        given()
            .when()
            .get("/api/salas/{id}/sorteio/admin/todos", salaId)
            .then()
            .statusCode(200)
            .body("rodada", equalTo(1))
            .body("pares", hasSize(4));

        assertTrue(auditoriaEventoRepository.listarPorSala(salaId, 0, 20).stream()
            .anyMatch(e -> e.getAcao() == AcaoAuditoria.CONSULTAR_TODOS_SORTEIOS));

        // 9. Admin refaz sorteio: motivo obrigatorio (400 se ausente) e sucesso com confirmacao+motivo
        given()
            .contentType(ContentType.JSON)
            .body(new RefazerSorteioRequestDTO(true, ""))
            .when()
            .post("/api/salas/{id}/sorteio/admin/refazer", salaId)
            .then()
            .statusCode(400)
            .contentType(containsString("application/problem+json"));

        mockMailbox.clear();
        given()
            .contentType(ContentType.JSON)
            .body(new RefazerSorteioRequestDTO(true, "Ajuste combinado com a familia"))
            .when()
            .post("/api/salas/{id}/sorteio/admin/refazer", salaId)
            .then()
            .statusCode(200)
            .body("rodada", equalTo(2))
            .body("pares", hasSize(4));

        // Rodada 1 preservada com ativo=false; Rodada 2 ativa com 4 pares validos
        List<SorteioPar> rodada1 = QuarkusTransaction.requiringNew().call(() ->
            sorteioParRepository.listarPorSalaERodada(salaId, 1));
        List<SorteioPar> rodada2Ativos = QuarkusTransaction.requiringNew().call(() ->
            sorteioParRepository.listarAtivosPorSala(salaId));
        assertEquals(4, rodada1.size());
        assertTrue(rodada1.stream().noneMatch(SorteioPar::isAtivo));
        assertEquals(4, rodada2Ativos.size());
        assertTrue(rodada2Ativos.stream().allMatch(p -> p.getRodada() == 2 && p.isAtivo()));

        // Auditoria de REFAZER_SORTEIO + notificacoes pos-commit enviadas sem revelar nomes
        assertTrue(auditoriaEventoRepository.listarPorSala(salaId, 0, 20).stream()
            .anyMatch(e -> e.getAcao() == AcaoAuditoria.REFAZER_SORTEIO));
        assertEquals(4, mockMailbox.getTotalMessagesSent());

        // 10. Resumo admin contem texto pronto de WhatsApp
        given()
            .when()
            .get("/api/salas/{id}/participacao/admin/resumo", salaId)
            .then()
            .statusCode(200)
            .body("totalConfirmados", equalTo(4))
            .body("textoGrupoWhatsapp", containsString("Participantes na sala (4)"));
    }

    private void entrarEConfirmar(Long salaId, String codigoConvite, String keycloakId, boolean confirmar) {
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u = usuarioRepository.findByKeycloakId(keycloakId).orElseThrow();
            br.unitins.amigosecreto.model.ParticipacaoSala ps = new br.unitins.amigosecreto.model.ParticipacaoSala();
            ps.setSala(salaRepository.findById(salaId));
            ps.setUsuario(u);
            ps.setConfirmado(confirmar);
            if (confirmar) {
                ps.setConfirmadoEm(OffsetDateTime.now(ZoneOffset.UTC));
            }
            salaRepository.getEntityManager().persist(ps);
        });
    }

    private void garantirUsuario(String kcId, String nome, String email, PapelUsuario papel) {
        QuarkusTransaction.requiringNew().run(() -> {
            if (usuarioRepository.findByKeycloakId(kcId).isEmpty()) {
                Usuario u = new Usuario();
                u.setKeycloakId(kcId);
                u.setNomeCompleto(nome);
                u.setEmail(email);
                u.setPapel(papel);
                usuarioRepository.persist(u);

                Portfolio p = new Portfolio();
                p.setUsuario(u);
                p.setNomeExibicao(nome);
                portfolioRepository.persist(p);
            }
        });
    }
}
