package br.unitins.amigosecreto.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import br.unitins.amigosecreto.dto.AdminCriarUsuarioRequestDTO;
import br.unitins.amigosecreto.dto.AdminEditarUsuarioRequestDTO;
import br.unitins.amigosecreto.dto.EntrarSalaRequestDTO;
import br.unitins.amigosecreto.dto.ExcluirSalaRequestDTO;
import br.unitins.amigosecreto.dto.ExecutarSorteioRequestDTO;
import br.unitins.amigosecreto.dto.SalaRequestDTO;
import br.unitins.amigosecreto.exception.UnauthorizedOperationException;
import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.PapelSala;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusSala;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.AuditoriaEventoRepository;
import br.unitins.amigosecreto.repository.ParticipacaoSalaRepository;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.KeycloakAuthGateway;
import br.unitins.amigosecreto.security.LoginRateLimitService;
import br.unitins.amigosecreto.service.SorteioService;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class RefinamentosV6IntegrationTest {

    private static final String ADMIN_KC = "kc-admin-v6";
    private static final String ORG_KC = "kc-org-v6";
    private static final String ORG_GOOGLE_KC = "kc-org-google-v6";
    private static final String MEMBRO_A_KC = "kc-membro-a-v6";
    private static final String MEMBRO_B_KC = "kc-membro-b-v6";

    @InjectMock
    KeycloakAuthGateway keycloakAuthGateway;

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    SalaRepository salaRepository;

    @Inject
    ParticipacaoSalaRepository participacaoSalaRepository;

    @Inject
    AuditoriaEventoRepository auditoriaEventoRepository;

    @Inject
    SorteioService sorteioService;

    @Inject
    LoginRateLimitService rateLimitService;

    @Inject
    MockMailbox mockMailbox;

    @BeforeEach
    void preparar() {
        rateLimitService.limparTudo();
        mockMailbox.clear();
        garantirUsuario(ADMIN_KC, "Admin Global V6", "admin.v6@familia.local", "+5563999900001", PapelUsuario.ADMIN, true, null);
        garantirUsuario(ORG_KC, "Organizador Comum", "org.v6@familia.local", "+5563999900002", PapelUsuario.PARTICIPANTE, true, null);
        garantirUsuario(ORG_GOOGLE_KC, "Organizador Google", "orggoogle.v6@gmail.com", "+5563999900003", PapelUsuario.PARTICIPANTE, false, "gsub-v6-org");
        garantirUsuario(MEMBRO_A_KC, "Tia Clara", "clara.v6@familia.local", "+5563999900004", PapelUsuario.PARTICIPANTE, true, null);
        garantirUsuario(MEMBRO_B_KC, "Tio Bento", "bento.v6@familia.local", "+5563999900005", PapelUsuario.PARTICIPANTE, true, null);
    }

    @Test
    @TestSecurity(user = ORG_KC, roles = "PARTICIPANTE")
    void organizadorComumNaoPodeVerParesSorteadosNemModoTesteNemAdminGlobal() {
        // 1. Cria sala propria como PARTICIPANTE -> vira ADMIN_SALA
        Long minhaSalaId = given()
            .contentType(ContentType.JSON)
            .body(new SalaRequestDTO(
                "Sala Sigilo " + UUID.randomUUID().toString().substring(0, 5),
                "Teste sigilo",
                OffsetDateTime.now(ZoneOffset.UTC).plusDays(2),
                3,
                "7,3,1"
            ))
            .when()
            .post("/api/salas")
            .then()
            .statusCode(201)
            .body("podeExcluir", equalTo(true))
            .body("prazoEncerrado", equalTo(false))
            .extract()
            .jsonPath()
            .getLong("id");

        adicionarParticipanteConfirmado(minhaSalaId, MEMBRO_A_KC);
        adicionarParticipanteConfirmado(minhaSalaId, MEMBRO_B_KC);

        // 2. Organizador executa sorteio -> 200, mas pares retornados vem VAZIOS para preservar sigilo!
        given()
            .contentType(ContentType.JSON)
            .body(new ExecutarSorteioRequestDTO(true))
            .when()
            .post("/api/salas/{id}/sorteio/admin/executar", minhaSalaId)
            .then()
            .statusCode(200)
            .body("rodada", equalTo(1))
            .body("pares", hasSize(0));

        // 3. Organizador (ADMIN_SALA) tenta ver /sorteio/admin/todos -> 403 Forbidden!
        given()
            .when()
            .get("/api/salas/{id}/sorteio/admin/todos", minhaSalaId)
            .then()
            .statusCode(403);

        // 4. Organizador tenta Modo de Teste, /api/admin/usuarios, /api/admin/salas e /api/admin/auditoria -> 403
        given().post("/api/admin/modo-teste/iniciar").then().statusCode(403);
        given().post("/api/admin/modo-teste/{id}/sair", minhaSalaId).then().statusCode(403);
        given().get("/api/admin/usuarios").then().statusCode(403);
        given().get("/api/admin/salas").then().statusCode(403);
        given().get("/api/admin/auditoria").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = ADMIN_KC, roles = "ADMIN")
    void adminGlobalModoTestePrazo1MinSorteioIsoladoESairComLimpezaCompleta() {
        // 1. Cria sala real para garantir que /modo-teste/{id}/sair NAO pode excluir sala real
        Long salaRealId = given()
            .contentType(ContentType.JSON)
            .body(new SalaRequestDTO(
                "Sala Real Protegida " + UUID.randomUUID().toString().substring(0, 5),
                "Real",
                OffsetDateTime.now(ZoneOffset.UTC).plusDays(5),
                3,
                "7,3,1"
            ))
            .when()
            .post("/api/salas")
            .then()
            .statusCode(201)
            .extract()
            .jsonPath()
            .getLong("id");

        given()
            .when()
            .post("/api/admin/modo-teste/{id}/sair", salaRealId)
            .then()
            .statusCode(409);

        // 2. Inicia Modo de Teste -> prazo ~ +1 minuto, 5 participantes (admin + 4 contas ficticias)
        OffsetDateTime antes = OffsetDateTime.now(ZoneOffset.UTC);
        var resp = given()
            .when()
            .post("/api/admin/modo-teste/iniciar")
            .then()
            .statusCode(201)
            .body("modoTeste", equalTo(true))
            .body("podeExcluir", equalTo(false))
            .body("totalConfirmados", equalTo(5))
            .extract();

        Long testSalaId = resp.jsonPath().getLong("id");
        OffsetDateTime prazo = OffsetDateTime.parse(resp.jsonPath().getString("prazoConfirmacao"));
        long diffSegundos = Duration.between(antes, prazo).getSeconds();
        assertTrue(diffSegundos >= 45 && diffSegundos <= 75, "Prazo deve ser de ~1 minuto (foi " + diffSegundos + "s)");

        // 3. Simula vencimento do prazo e dispara sorteio automatico -> contas ficticias NAO recebem email real
        mockMailbox.clear();
        QuarkusTransaction.requiringNew().run(() -> {
            Sala s = salaRepository.findById(testSalaId);
            s.setPrazoConfirmacao(OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(2));
        });
        var exec = sorteioService.executarSeVencido(testSalaId);
        assertEquals(SorteioService.ResultadoExecucaoAgendada.EXECUTADO, exec.resultado());
        assertEquals(5, exec.confirmados());
        // Apenas o admin real recebe email (nunca os 4 ficticios @modo-teste.invalid)
        assertEquals(1, mockMailbox.getTotalMessagesSent());

        // 4. Admin global consegue ver os 5 pares sorteados e registra auditoria
        given()
            .when()
            .get("/api/salas/{id}/sorteio/admin/todos", testSalaId)
            .then()
            .statusCode(200)
            .body("pares", hasSize(5));

        // 5. Sair do Modo de Teste remove a sala e as 4 contas ficticias, preservando auditoria
        given()
            .when()
            .post("/api/admin/modo-teste/{id}/sair", testSalaId)
            .then()
            .statusCode(204);

        QuarkusTransaction.requiringNew().run(() -> {
            assertNull(salaRepository.findById(testSalaId), "Sala de teste deve ser removida");
            long contasTesteRestantes = usuarioRepository.count("contaTeste = true");
            assertEquals(0L, contasTesteRestantes, "Contas ficticias da sala de teste devem ser removidas");
        });

        // Auditoria preservada com SAIR_MODO_TESTE acessivel via GET /api/admin/auditoria
        given()
            .when()
            .get("/api/admin/auditoria")
            .then()
            .statusCode(200)
            .body("items.acao", hasItem("SAIR_MODO_TESTE"));
    }

    @Test
    @TestSecurity(user = ORG_KC, roles = "PARTICIPANTE")
    void exclusaoDeSalaExigeCriadorESenhaValidaEPreservaAuditoria() {
        String nomeSala = "Sala Para Excluir " + UUID.randomUUID().toString().substring(0, 5);
        Long salaId = given()
            .contentType(ContentType.JSON)
            .body(new SalaRequestDTO(nomeSala, "Desc", OffsetDateTime.now(ZoneOffset.UTC).plusDays(3), 3, "7,3,1"))
            .when()
            .post("/api/salas")
            .then()
            .statusCode(201)
            .extract()
            .jsonPath()
            .getLong("id");

        // Senha incorreta -> 403
        doThrow(new UnauthorizedOperationException("E-mail ou senha invalidos."))
            .when(keycloakAuthGateway)
            .validarSenhaAtual("org.v6@familia.local", "SenhaErrada123");

        given()
            .contentType(ContentType.JSON)
            .body(new ExcluirSalaRequestDTO("SenhaErrada123", null))
            .when()
            .post("/api/salas/{id}/excluir", salaId)
            .then()
            .statusCode(403);

        // Senha correta -> 204 e sala removida preservando auditoria
        doNothing().when(keycloakAuthGateway).validarSenhaAtual("org.v6@familia.local", "SenhaCorreta123");

        given()
            .contentType(ContentType.JSON)
            .body(new ExcluirSalaRequestDTO("SenhaCorreta123", null))
            .when()
            .post("/api/salas/{id}/excluir", salaId)
            .then()
            .statusCode(204);

        QuarkusTransaction.requiringNew().run(() -> {
            assertNull(salaRepository.findById(salaId));
            long auditExclusao = auditoriaEventoRepository.count("acao = ?1 and salaNomeSnapshot = ?2",
                AcaoAuditoria.EXCLUIR_SALA, nomeSala);
            assertEquals(1L, auditExclusao);
        });
    }

    @Test
    @TestSecurity(user = ORG_GOOGLE_KC, roles = "PARTICIPANTE")
    void exclusaoDeSalaParaContaGoogleSemSenhaLocalExigeNomeExatoDaSala() {
        String nomeSala = "Natal Google " + UUID.randomUUID().toString().substring(0, 5);
        Long salaId = given()
            .contentType(ContentType.JSON)
            .body(new SalaRequestDTO(nomeSala, "Desc", OffsetDateTime.now(ZoneOffset.UTC).plusDays(3), 3, "7,3,1"))
            .when()
            .post("/api/salas")
            .then()
            .statusCode(201)
            .extract()
            .jsonPath()
            .getLong("id");

        // Nome errado -> 400
        given()
            .contentType(ContentType.JSON)
            .body(new ExcluirSalaRequestDTO(null, "Nome Errado"))
            .when()
            .post("/api/salas/{id}/excluir", salaId)
            .then()
            .statusCode(400);

        // Nome exato -> 204
        given()
            .contentType(ContentType.JSON)
            .body(new ExcluirSalaRequestDTO(null, nomeSala))
            .when()
            .post("/api/salas/{id}/excluir", salaId)
            .then()
            .statusCode(204);
    }

    @Test
    @TestSecurity(user = ORG_KC, roles = "PARTICIPANTE")
    void bloqueiaEntrarERotacionarCodigoAposPrazoVencidoEDeduplicaFamilia() {
        // Sala 1 com prazo vencido
        var s1Resp = given()
            .contentType(ContentType.JSON)
            .body(new SalaRequestDTO("Sala Prazo " + UUID.randomUUID().toString().substring(0, 5), null,
                OffsetDateTime.now(ZoneOffset.UTC).plusDays(2), 3, "7,3,1"))
            .when()
            .post("/api/salas")
            .then()
            .statusCode(201)
            .extract();
        Long sala1Id = s1Resp.jsonPath().getLong("id");
        String codigo1 = s1Resp.jsonPath().getString("codigoConvite");

        // Sala 2 ativa com o mesmo membro A (para testar deduplicacao em /api/perfis/familia)
        Long sala2Id = given()
            .contentType(ContentType.JSON)
            .body(new SalaRequestDTO("Sala Dois " + UUID.randomUUID().toString().substring(0, 5), null,
                OffsetDateTime.now(ZoneOffset.UTC).plusDays(4), 3, "7,3,1"))
            .when()
            .post("/api/salas")
            .then()
            .statusCode(201)
            .extract()
            .jsonPath()
            .getLong("id");

        adicionarParticipanteConfirmado(sala1Id, MEMBRO_A_KC);
        adicionarParticipanteConfirmado(sala2Id, MEMBRO_A_KC);

        // Sala alheia (do ADMIN) na qual ORG_KC nao participa
        Long salaAlheiaId = criarSalaDireta(ADMIN_KC, "Sala Alheia V6");

        // 1. Vence prazo da sala1 -> rotacionar e entrar retornam 409 Conflict
        QuarkusTransaction.requiringNew().run(() -> {
            Sala s = salaRepository.findById(sala1Id);
            s.setPrazoConfirmacao(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(5));
        });

        given()
            .contentType(ContentType.JSON)
            .body("{}")
            .when()
            .post("/api/salas/{id}/convite/rotacionar", sala1Id)
            .then()
            .statusCode(409);

        given()
            .contentType(ContentType.JSON)
            .body(new EntrarSalaRequestDTO(codigo1))
            .when()
            .post("/api/salas/entrar")
            .then()
            .statusCode(409);

        // 2. /api/perfis/familia sem salaId deduplica Tia Clara (aparece 1 vez com >= 2 salasEmComum), nao vaza sala alheia nem email/telefone
        given()
            .queryParam("busca", "Tia Clara")
            .when()
            .get("/api/perfis/familia")
            .then()
            .statusCode(200)
            .body("items", hasSize(1))
            .body("items[0].salasEmComum", hasSize(greaterThanOrEqualTo(2)))
            .body("items[0].salasEmComum", not(hasItem("Sala Alheia V6")))
            .body(not(containsString("clara.v6@familia.local")))
            .body(not(containsString("999900004")));

        // 3. /api/perfis/familia com salaId alheia -> 403 Forbidden
        given()
            .queryParam("salaId", salaAlheiaId)
            .when()
            .get("/api/perfis/familia")
            .then()
            .statusCode(403);
    }

    @Test
    @TestSecurity(user = ADMIN_KC, roles = "ADMIN")
    void adminGlobalCrudCompletoUsuariosSalasGlobaisEFiltroPorSala() {
        // Cria sala pertencente a ORG_KC (ADMIN_KC NAO participa dela)
        Long salaDeOutro = criarSalaDireta(ORG_KC, "Sala Sem Admin Global");
        adicionarParticipanteConfirmado(salaDeOutro, MEMBRO_A_KC);

        // 1. GET /api/admin/salas lista todas as salas do sistema (incluindo salaDeOutro)
        given()
            .when()
            .get("/api/admin/salas")
            .then()
            .statusCode(200)
            .body("id", hasItem(salaDeOutro.intValue()));

        // 2. GET /api/admin/usuarios?salaId=salaDeOutro lista usuarios dessa sala mesmo sem o admin nela
        given()
            .queryParam("salaId", salaDeOutro)
            .when()
            .get("/api/admin/usuarios")
            .then()
            .statusCode(200)
            .body("items.email", hasItem("clara.v6@familia.local"));

        // 3. POST /api/admin/usuarios cria novo usuario com telefone normalizado
        String sufixo = UUID.randomUUID().toString().substring(0, 6);
        String novoEmail = "crud." + sufixo + "@familia.local";
        when(keycloakAuthGateway.criarUsuarioParticipante(eq("Prima Helena"), eq(novoEmail), eq("SenhaForte123")))
            .thenReturn("kc-crud-" + sufixo);

        Long novoId = given()
            .contentType(ContentType.JSON)
            .body(new AdminCriarUsuarioRequestDTO("Prima Helena", novoEmail, "(63) 99222-3344", "SenhaForte123", PapelUsuario.PARTICIPANTE))
            .when()
            .post("/api/admin/usuarios")
            .then()
            .statusCode(201)
            .body("telefone", equalTo("+5563992223344"))
            .body("papel", equalTo("PARTICIPANTE"))
            .extract()
            .jsonPath()
            .getLong("id");

        // E-mail duplicado -> 409
        given()
            .contentType(ContentType.JSON)
            .body(new AdminCriarUsuarioRequestDTO("Outra", novoEmail, "(63) 99222-3344", "SenhaForte123", PapelUsuario.PARTICIPANTE))
            .when()
            .post("/api/admin/usuarios")
            .then()
            .statusCode(409);

        // 4. PUT /api/admin/usuarios/{id} edita usuario e sincroniza Keycloak
        String emailEditado = "helena.edit." + sufixo + "@familia.local";
        doNothing().when(keycloakAuthGateway).atualizarDadosUsuario("kc-crud-" + sufixo, "Helena Editada", emailEditado);

        given()
            .contentType(ContentType.JSON)
            .body(new AdminEditarUsuarioRequestDTO("Helena Editada", emailEditado, "(63) 99888-1122", PapelUsuario.PARTICIPANTE))
            .when()
            .put("/api/admin/usuarios/{id}", novoId)
            .then()
            .statusCode(200)
            .body("nomeCompleto", equalTo("Helena Editada"))
            .body("email", equalTo(emailEditado))
            .body("telefone", equalTo("+5563998881122"));

        // 5. Protecao: admin nao pode remover proprio papel de ADMIN via PUT -> 409
        Long adminId = usuarioRepository.findByKeycloakId(ADMIN_KC).orElseThrow().getId();
        given()
            .contentType(ContentType.JSON)
            .body(new AdminEditarUsuarioRequestDTO("Admin Global V6", "admin.v6@familia.local", "(63) 99990-0001", PapelUsuario.PARTICIPANTE))
            .when()
            .put("/api/admin/usuarios/{id}", adminId)
            .then()
            .statusCode(409);

        // 6. Auditoria contem CRIAR_USUARIO_ADMIN e EDITAR_USUARIO_ADMIN
        given()
            .when()
            .get("/api/admin/auditoria")
            .then()
            .statusCode(200)
            .body("totalItems", greaterThanOrEqualTo(2))
            .body("items.acao", hasItem("CRIAR_USUARIO_ADMIN"))
            .body("items.acao", hasItem("EDITAR_USUARIO_ADMIN"));

        // 7. GET /api/salas/{id} visto por Admin global em sala de terceiro: organizadorNome presente, sem vazar email/telefone, podeGerenciar=true e meuPapelNaSala=null
        given()
            .when()
            .get("/api/salas/{id}", salaDeOutro)
            .then()
            .statusCode(200)
            .body("organizadorNome", equalTo("Organizador Comum"))
            .body("podeGerenciar", equalTo(true))
            .body("meuPapelNaSala", org.hamcrest.Matchers.nullValue())
            .body(not(containsString("org.v6@familia.local")))
            .body(not(containsString("999900002")));

        // 8. GET /api/admin/usuarios?somenteOrganizadores=true inclui ORG_KC e nao inclui Tia Clara (somente participante)
        given()
            .queryParam("salaId", salaDeOutro)
            .queryParam("somenteOrganizadores", true)
            .when()
            .get("/api/admin/usuarios")
            .then()
            .statusCode(200)
            .body("items.email", hasItem("org.v6@familia.local"))
            .body("items.email", not(hasItem("clara.v6@familia.local")));
    }

    @Test
    @TestSecurity(user = MEMBRO_A_KC, roles = "PARTICIPANTE")
    void familiaExibeAdminSistemaESalasQueOrganizaSemVazarSalasAlheias() {
        String nomeSalaComum = "Sala Comum Papeis " + UUID.randomUUID().toString().substring(0, 5);
        String nomeSalaAlheiaOrg = "Sala Privada Org " + UUID.randomUUID().toString().substring(0, 5);
        Long salaComumId = criarSalaDireta(ORG_KC, nomeSalaComum);
        criarSalaDireta(ORG_KC, nomeSalaAlheiaOrg);
        adicionarParticipanteConfirmado(salaComumId, MEMBRO_A_KC);
        adicionarParticipanteConfirmado(salaComumId, ADMIN_KC);

        // Detalhe da sala para participante mostra organizadorNome sem vazar email/telefone
        given()
            .when()
            .get("/api/salas/{id}", salaComumId)
            .then()
            .statusCode(200)
            .body("organizadorNome", equalTo("Organizador Comum"))
            .body("meuPapelNaSala", equalTo("PARTICIPANTE"))
            .body("podeGerenciar", equalTo(false))
            .body(not(containsString("org.v6@familia.local")))
            .body(not(containsString("999900002")));

        // Familia sem filtro de sala: Organizador Comum tem salasQueOrganiza contendo nomeSalaComum, NUNCA nomeSalaAlheiaOrg
        given()
            .queryParam("busca", "Organizador Comum")
            .when()
            .get("/api/perfis/familia")
            .then()
            .statusCode(200)
            .body("items[0].adminSistema", equalTo(false))
            .body("items[0].salasQueOrganiza", hasItem(nomeSalaComum))
            .body("items[0].salasQueOrganiza", not(hasItem(nomeSalaAlheiaOrg)))
            .body(not(containsString("org.v6@familia.local")));

        // Familia sem filtro de sala: Admin Global V6 tem adminSistema=true e nao organiza nomeSalaComum
        given()
            .queryParam("busca", "Admin Global V6")
            .when()
            .get("/api/perfis/familia")
            .then()
            .statusCode(200)
            .body("items[0].adminSistema", equalTo(true))
            .body("items[0].salasQueOrganiza", not(hasItem(nomeSalaComum)))
            .body(not(containsString("admin.v6@familia.local")));

        // Familia filtrada pela salaComumId: Organizador Comum aparece como organizador dela
        given()
            .queryParam("salaId", salaComumId)
            .queryParam("busca", "Organizador Comum")
            .when()
            .get("/api/perfis/familia")
            .then()
            .statusCode(200)
            .body("items[0].salasQueOrganiza", hasItem(nomeSalaComum));
    }

    private Long criarSalaDireta(String criadorKc, String nome) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Usuario criador = usuarioRepository.findByKeycloakId(criadorKc).orElseThrow();
            Sala s = new Sala();
            s.setNome(nome);
            s.setCodigoConvite(br.unitins.amigosecreto.security.TokenHashUtil.gerarCodigoConvite());
            s.setPrazoConfirmacao(OffsetDateTime.now(ZoneOffset.UTC).plusDays(5));
            s.setStatus(StatusSala.ABERTA);
            s.setCriadoPor(criador);
            salaRepository.persist(s);

            ParticipacaoSala ps = new ParticipacaoSala();
            ps.setSala(s);
            ps.setUsuario(criador);
            ps.setPapelSala(PapelSala.ADMIN_SALA);
            ps.setConfirmado(true);
            ps.setConfirmadoEm(OffsetDateTime.now(ZoneOffset.UTC));
            participacaoSalaRepository.persist(ps);
            return s.getId();
        });
    }

    private void adicionarParticipanteConfirmado(Long salaId, String kcId) {
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u = usuarioRepository.findByKeycloakId(kcId).orElseThrow();
            Sala s = salaRepository.findById(salaId);
            ParticipacaoSala ps = new ParticipacaoSala();
            ps.setSala(s);
            ps.setUsuario(u);
            ps.setPapelSala(PapelSala.PARTICIPANTE);
            ps.setConfirmado(true);
            ps.setConfirmadoEm(OffsetDateTime.now(ZoneOffset.UTC));
            participacaoSalaRepository.persist(ps);
        });
    }

    private void garantirUsuario(
        String kcId,
        String nome,
        String email,
        String telefone,
        PapelUsuario papel,
        boolean possuiSenhaLocal,
        String googleSub
    ) {
        QuarkusTransaction.requiringNew().run(() -> {
            var existente = usuarioRepository.findByKeycloakId(kcId);
            if (existente.isPresent()) {
                Usuario u = existente.get();
                u.setPossuiSenhaLocal(possuiSenhaLocal);
                u.setGoogleSub(googleSub);
                return;
            }
            Usuario u = new Usuario();
            u.setKeycloakId(kcId);
            u.setNomeCompleto(nome);
            u.setEmail(email);
            u.setTelefone(telefone);
            u.setPapel(papel);
            u.setPossuiSenhaLocal(possuiSenhaLocal);
            u.setGoogleSub(googleSub);
            usuarioRepository.persist(u);

            Portfolio p = new Portfolio();
            p.setUsuario(u);
            p.setNomeExibicao(nome);
            p.setDesejosPresente("Café e livros");
            portfolioRepository.persist(p);
        });
    }
}
