package br.unitins.amigosecreto.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.AuditoriaEventoRepository;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.BffSession;
import br.unitins.amigosecreto.security.BffSessionStore;
import br.unitins.amigosecreto.security.KeycloakAuthGateway;
import br.unitins.amigosecreto.service.AdminUsuarioService;
import br.unitins.amigosecreto.service.AuditoriaService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.inject.Inject;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class AdminPromocaoETutorialIntegrationTest {

    private static final String ADMIN_KC = "kc-admin-promo";
    private static final String PART_KC = "kc-part-promo";

    @InjectMock
    KeycloakAuthGateway keycloakAuthGateway;

    @InjectMock
    AuditoriaService auditoriaService;

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    AuditoriaEventoRepository auditoriaEventoRepository;

    @Inject
    BffSessionStore sessionStore;

    @Inject
    AdminUsuarioService adminUsuarioService;

    private Long adminId;
    private Long participanteId;

    @BeforeEach
    void preparar() {
        reset(keycloakAuthGateway, auditoriaService);
        sessionStore.limparTudo();
        adminId = garantirUsuario(ADMIN_KC, "Admin Principal", "admin.promo@familia.local", PapelUsuario.ADMIN);
        participanteId = garantirUsuario(PART_KC, "Familiar Comum", "part.promo@familia.local", PapelUsuario.PARTICIPANTE);

        // Garante estado limpo antes de cada teste
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario a = usuarioRepository.findById(adminId);
            a.reativar();
            a.setPapel(PapelUsuario.ADMIN);
            a.setTutorialParticipanteConcluidoEm(null);
            a.setTutorialAdminConcluidoEm(null);

            Usuario p = usuarioRepository.findById(participanteId);
            p.reativar();
            p.setPapel(PapelUsuario.PARTICIPANTE);
            p.setTutorialParticipanteConcluidoEm(null);
            p.setTutorialAdminConcluidoEm(null);
        });
    }

    @Test
    @TestSecurity(user = PART_KC, roles = "PARTICIPANTE")
    void participanteRecebe403AoTentarPromoverRevogarOuGerenciarTutorialAdmin() {
        given()
            .when()
            .patch("/api/admin/usuarios/{id}/promover-admin", participanteId)
            .then()
            .statusCode(403)
            .contentType(containsString("application/problem+json"));

        given()
            .when()
            .patch("/api/admin/usuarios/{id}/revogar-admin", adminId)
            .then()
            .statusCode(403);

        // Participante conclui tutorial PARTICIPANTE sem afetar ADMIN
        given()
            .when()
            .post("/api/auth/me/tutorial/PARTICIPANTE/concluir")
            .then()
            .statusCode(200)
            .body("tutorialParticipanteConcluido", equalTo(true))
            .body("tutorialAdminConcluido", equalTo(false))
            .body("deveExibirTutorialParticipante", equalTo(false))
            .body("deveExibirTutorialAdmin", equalTo(false));

        // Participante recebe 403 ao tentar concluir ou resetar tutorial ADMIN
        given()
            .when()
            .post("/api/auth/me/tutorial/ADMIN/concluir")
            .then()
            .statusCode(403)
            .contentType(containsString("application/problem+json"));

        given()
            .when()
            .delete("/api/auth/me/tutorial/ADMIN/resetar")
            .then()
            .statusCode(403);

        // Tipo invalido -> 400
        given()
            .when()
            .post("/api/auth/me/tutorial/INVALIDO/concluir")
            .then()
            .statusCode(400)
            .contentType(containsString("application/problem+json"));
    }

    @Test
    @TestSecurity(user = ADMIN_KC, roles = "ADMIN")
    void adminPromoveParticipanteInvalidaSessaoDisparaTutorialERevogaComProtecoes() {
        // Cria sessao BFF ativa do participante antes da promocao
        BffSession sessaoAntiga = sessionStore.criarSessao(
            participanteId,
            PART_KC,
            "part.promo@familia.local",
            Set.of("PARTICIPANTE"),
            "at",
            "rt",
            Instant.now().plusSeconds(300)
        );
        assertTrue(sessionStore.buscarValida(sessaoAntiga.sessionId()).isPresent());

        // 1. Admin nao pode rebaixar a si mesmo -> 409
        given()
            .when()
            .patch("/api/admin/usuarios/{id}/revogar-admin", adminId)
            .then()
            .statusCode(409)
            .contentType(containsString("application/problem+json"));

        // 2. Promover participante -> 200, papel ADMIN, sessao antiga invalidada, auditoria registrada
        given()
            .when()
            .patch("/api/admin/usuarios/{id}/promover-admin", participanteId)
            .then()
            .statusCode(200)
            .body("papel", equalTo("ADMIN"))
            .body("tutorialAdminConcluido", equalTo(false));

        verify(keycloakAuthGateway, times(1)).promoverParaAdmin(PART_KC);
        verify(auditoriaService, times(1)).registrar(any(), any(), org.mockito.ArgumentMatchers.eq(AcaoAuditoria.PROMOVER_ADMIN), any());
        assertTrue(sessionStore.buscarValida(sessaoAntiga.sessionId()).isEmpty(), "Sessao antiga do promovido deve ser invalidada");

        // Verifica que usuario promovido tem tutorialAdminConcluidoEm == null (dispara tutorial Admin no /me)
        Usuario promovido = usuarioRepository.findById(participanteId);
        assertEquals(PapelUsuario.ADMIN, promovido.getPapel());
        assertNull(promovido.getTutorialAdminConcluidoEm());

        // Promover novamente e idempotente (nao chama Keycloak de novo)
        given()
            .when()
            .patch("/api/admin/usuarios/{id}/promover-admin", participanteId)
            .then()
            .statusCode(200)
            .body("papel", equalTo("ADMIN"));
        verify(keycloakAuthGateway, times(1)).promoverParaAdmin(PART_KC);

        // 3. Rebaixamento valido havendo >= 2 admins ativos
        BffSession sessaoAdminAlvo = sessionStore.criarSessao(
            participanteId,
            PART_KC,
            "part.promo@familia.local",
            Set.of("ADMIN", "PARTICIPANTE"),
            "at2",
            "rt2",
            Instant.now().plusSeconds(300)
        );

        given()
            .when()
            .patch("/api/admin/usuarios/{id}/revogar-admin", participanteId)
            .then()
            .statusCode(200)
            .body("papel", equalTo("PARTICIPANTE"));

        verify(keycloakAuthGateway, times(1)).revogarAdmin(PART_KC);
        verify(auditoriaService, times(1)).registrar(any(), any(), org.mockito.ArgumentMatchers.eq(AcaoAuditoria.REVOGAR_ADMIN), any());
        assertTrue(sessionStore.buscarValida(sessaoAdminAlvo.sessionId()).isEmpty(), "Sessao antiga do revogado deve ser invalidada imediatamente");
        PapelUsuario papelAtual = QuarkusTransaction.requiringNew().call(() -> usuarioRepository.findById(participanteId).getPapel());
        assertEquals(PapelUsuario.PARTICIPANTE, papelAtual);
    }

    @Test
    @TestSecurity(user = ADMIN_KC, roles = "ADMIN")
    void deveExecutarRollbackCompensatorioNoKeycloakSeBancoFalharDurantePromocao() {
        doThrow(new RuntimeException("Erro simulado no Postgres ao gravar auditoria"))
            .when(auditoriaService)
            .registrar(any(), any(), org.mockito.ArgumentMatchers.eq(AcaoAuditoria.PROMOVER_ADMIN), any());

        Usuario admin = usuarioRepository.findById(adminId);
        assertThrows(RuntimeException.class, () -> adminUsuarioService.promoverAdmin(participanteId, admin));

        // Promoveu no Keycloak e compensou revogando ao falhar a transacao no banco
        verify(keycloakAuthGateway, times(1)).promoverParaAdmin(PART_KC);
        verify(keycloakAuthGateway, times(1)).revogarAdmin(PART_KC);
        assertEquals(PapelUsuario.PARTICIPANTE, usuarioRepository.findById(participanteId).getPapel());
    }

    @Test
    @TestSecurity(user = ADMIN_KC, roles = "ADMIN")
    void deveBloquearRevogacaoDoUltimoAdminAtivoEValidarFluxoTutorialAdmin() {
        // Garante que apenas 1 admin ativo existe no banco de teste
        QuarkusTransaction.requiringNew().run(() -> {
            for (Usuario u : usuarioRepository.listarAdminsAtivos()) {
                if (!u.getId().equals(adminId)) {
                    u.setPapel(PapelUsuario.PARTICIPANTE);
                }
            }
        });

        // Outro admin ficticio tentando revogar o unico admin ativo -> 409
        Long segundoId = garantirUsuario(
            "kc-outro-" + UUID.randomUUID().toString().substring(0, 6),
            "Outro Usuario",
            "outro." + UUID.randomUUID().toString().substring(0, 6) + "@familia.local",
            PapelUsuario.PARTICIPANTE
        );
        Usuario outro = usuarioRepository.findById(segundoId);
        assertThrows(
            br.unitins.amigosecreto.exception.ConflictException.class,
            () -> adminUsuarioService.revogarAdmin(adminId, outro)
        );
        verify(keycloakAuthGateway, never()).revogarAdmin(ADMIN_KC);

        // Fluxo de tutorial do ADMIN: /me inicialmente pede ambos tutoriais
        given()
            .when()
            .get("/api/auth/me")
            .then()
            .statusCode(200)
            .body("deveExibirTutorialParticipante", equalTo(true))
            .body("deveExibirTutorialAdmin", equalTo(true));

        // Conclui tutorial ADMIN e verifica idempotencia do timestamp
        given()
            .when()
            .post("/api/auth/me/tutorial/ADMIN/concluir")
            .then()
            .statusCode(200)
            .body("tutorialAdminConcluido", equalTo(true))
            .body("deveExibirTutorialAdmin", equalTo(false))
            .body("tutorialParticipanteConcluido", equalTo(false));

        OffsetDateTime primeiraConclusao = usuarioRepository.findById(adminId).getTutorialAdminConcluidoEm();
        assertNotNull(primeiraConclusao);

        given()
            .when()
            .post("/api/auth/me/tutorial/ADMIN/concluir")
            .then()
            .statusCode(200);
        assertEquals(primeiraConclusao, usuarioRepository.findById(adminId).getTutorialAdminConcluidoEm());

        // Resetar tutorial ADMIN volta para null e deveExibirTutorialAdmin=true
        given()
            .when()
            .delete("/api/auth/me/tutorial/ADMIN/resetar")
            .then()
            .statusCode(200)
            .body("tutorialAdminConcluido", equalTo(false))
            .body("deveExibirTutorialAdmin", equalTo(true));
    }

    private Long garantirUsuario(String kcId, String nome, String email, PapelUsuario papel) {
        return QuarkusTransaction.requiringNew().call(() ->
            usuarioRepository.findByKeycloakId(kcId)
                .map(Usuario::getId)
                .orElseGet(() -> {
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
                    return u.getId();
                })
        );
    }
}
