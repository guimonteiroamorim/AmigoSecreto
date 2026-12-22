package br.unitins.amigosecreto.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;

import br.unitins.amigosecreto.dto.EntrarSalaRequestDTO;
import br.unitins.amigosecreto.dto.ExcluirSalaRequestDTO;
import br.unitins.amigosecreto.dto.ExecutarSorteioRequestDTO;
import br.unitins.amigosecreto.dto.RefazerSorteioRequestDTO;
import br.unitins.amigosecreto.dto.SalaRequestDTO;
import br.unitins.amigosecreto.model.HistoricoSala;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.HistoricoSalaRepository;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.KeycloakAuthGateway;
import br.unitins.amigosecreto.service.ModoTesteService;
import br.unitins.amigosecreto.service.SorteioService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class HistoricoERevelacaoV7IntegrationTest {

    private static final String ADMIN_KC = "kc-admin-v7";
    private static final String ORG_KC = "kc-org-v7";
    private static final String P1_KC = "kc-p1-v7";
    private static final String P2_KC = "kc-p2-v7";

    @InjectMock
    KeycloakAuthGateway keycloakAuthGateway;

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    SalaRepository salaRepository;

    @Inject
    HistoricoSalaRepository historicoSalaRepository;

    @Inject
    SorteioService sorteioService;

    @Inject
    ModoTesteService modoTesteService;

    @BeforeEach
    void preparar() {
        doNothing().when(keycloakAuthGateway).validarSenhaAtual(anyString(), anyString());
        garantirUsuario(ADMIN_KC, "Admin V7", "admin.v7@familia.local", PapelUsuario.ADMIN, "Admin V7", "Café especial", "Sem açúcar");
        garantirUsuario(ORG_KC, "Organizador V7", "org.v7@familia.local", PapelUsuario.PARTICIPANTE, "Tio Org", "Livro de história", "Capa dura");
        garantirUsuario(P1_KC, "Ana V7", "ana.v7@familia.local", PapelUsuario.PARTICIPANTE, "Aninha", "Chocolate amargo", "70% cacau");
        garantirUsuario(P2_KC, "Bruno V7", "bruno.v7@familia.local", PapelUsuario.PARTICIPANTE, "Brunão", "Camiseta M", "Cor verde");
    }

    @Test
    @TestSecurity(user = ORG_KC, roles = "PARTICIPANTE")
    void deveGravarHistoricoNaSalaRealRevelarIdempotenteEManterSnapshotAposExclusao() {
        String nomeSala = "Natal V7 " + UUID.randomUUID().toString().substring(0, 6);

        // 1. Organizador cria sala real
        Map<String, Object> criada = given()
            .contentType(ContentType.JSON)
            .body(new SalaRequestDTO(
                nomeSala,
                "Presente até R$ 80",
                OffsetDateTime.now(ZoneOffset.UTC).plusDays(2),
                3,
                "7,3,1"
            ))
            .when()
            .post("/api/salas")
            .then()
            .statusCode(201)
            .extract()
            .as(Map.class);

        Long salaId = ((Number) criada.get("id")).longValue();
        String codigo = (String) criada.get("codigoConvite");

        // 2. P1 e P2 entram na sala
        entrarNaSalaDireto(P1_KC, codigo);
        entrarNaSalaDireto(P2_KC, codigo);

        // 3. Antes do sorteio, POST /meu/revelar retorna 409
        given()
            .contentType(ContentType.JSON)
            .when()
            .post("/api/salas/{salaId}/sorteio/meu/revelar", salaId)
            .then()
            .statusCode(409);

        // 4. Organizador executa sorteio (grava snapshot congelado em historico_sala)
        given()
            .contentType(ContentType.JSON)
            .body(new ExecutarSorteioRequestDTO(true))
            .when()
            .post("/api/salas/{salaId}/sorteio/admin/executar", salaId)
            .then()
            .statusCode(200);

        List<HistoricoSala> snapshots = listarSnapshotsNoBanco(salaId);
        assertEquals(1, snapshots.size());
        assertEquals(nomeSala, snapshots.get(0).getNomeSala());
        assertFalse(snapshots.get(0).isSalaExcluida());
        assertFalse(snapshots.get(0).isSubstituida());
        assertEquals(3, snapshots.get(0).getTotalParticipantes());

        // 5. GET /meu inicialmente retorna jaRevelado=false (nao marca automaticamente)
        given()
            .when()
            .get("/api/salas/{salaId}/sorteio/meu", salaId)
            .then()
            .statusCode(200)
            .body("jaRevelado", equalTo(false))
            .body("primeiraRevelacaoEm", nullValue())
            .body("descricaoSala", equalTo("Presente até R$ 80"));

        // 6. Primeiro POST /meu/revelar grava primeiraRevelacaoEm
        String primeiraTimestamp = given()
            .contentType(ContentType.JSON)
            .when()
            .post("/api/salas/{salaId}/sorteio/meu/revelar", salaId)
            .then()
            .statusCode(200)
            .body("jaRevelado", equalTo(true))
            .body("primeiraRevelacaoEm", notNullValue())
            .extract()
            .path("primeiraRevelacaoEm");

        // 7. Segundo POST /meu/revelar e idempotente e preserva exatamente o mesmo timestamp
        String segundaTimestamp = given()
            .contentType(ContentType.JSON)
            .when()
            .post("/api/salas/{salaId}/sorteio/meu/revelar", salaId)
            .then()
            .statusCode(200)
            .body("jaRevelado", equalTo(true))
            .extract()
            .path("primeiraRevelacaoEm");
        assertEquals(primeiraTimestamp, segundaTimestamp);

        // 8. Refazer sorteio marca rodada 1 como substituida e cria rodada 2 ativa
        given()
            .contentType(ContentType.JSON)
            .body(new RefazerSorteioRequestDTO(true, "Teste de nova rodada"))
            .when()
            .post("/api/salas/{salaId}/sorteio/admin/refazer", salaId)
            .then()
            .statusCode(200);

        List<HistoricoSala> aposRefazer = listarSnapshotsNoBanco(salaId);
        assertEquals(2, aposRefazer.size());
        assertFalse(aposRefazer.get(0).isSubstituida()); // rodada 2
        assertTrue(aposRefazer.get(1).isSubstituida());  // rodada 1

        // 9. GET /api/historico retorna apenas a rodada ativa, sem e-mails/telefones e apenas meuAmigoSecreto
        String bodyJson = given()
            .when()
            .get("/api/historico")
            .then()
            .statusCode(200)
            .body("items.nomeSala", hasItem(nomeSala))
            .extract()
            .asString();

        assertFalse(bodyJson.contains("ana.v7@familia.local"), "Historico nunca deve vazar e-mail");
        assertFalse(bodyJson.contains("bruno.v7@familia.local"), "Historico nunca deve vazar e-mail");
        assertFalse(bodyJson.contains("pares"), "Organizador nunca deve ver lista de pares de terceiros");

        // 10. Excluir sala com sorteio funciona sem erro de FK e preserva snapshot com salaExcluida=true
        given()
            .contentType(ContentType.JSON)
            .body(new ExcluirSalaRequestDTO("SenhaSegura123", null))
            .when()
            .post("/api/salas/{salaId}/excluir", salaId)
            .then()
            .statusCode(204);

        List<HistoricoSala> aposExclusao = listarSnapshotsNoBanco(salaId);
        assertEquals(2, aposExclusao.size());
        assertTrue(aposExclusao.get(0).isSalaExcluida());
        assertNotNull(aposExclusao.get(0).getSalaExcluidaEm());

        // GET /api/historico continua exibindo a sala excluida com salaExcluida=true e dicas congeladas
        given()
            .when()
            .get("/api/historico")
            .then()
            .statusCode(200)
            .body("items.find { it.salaOrigemId == " + salaId + " }.salaExcluida", equalTo(true))
            .body("items.find { it.salaOrigemId == " + salaId + " }.meuAmigoSecreto.nome", notNullValue())
            .body("items.find { it.salaOrigemId == " + salaId + " }.meuAmigoSecreto.dicas", notNullValue());
    }

    @Test
    @TestSecurity(user = ORG_KC, roles = "PARTICIPANTE")
    void excluirSalaSemSorteioNaoDeveCriarRegistroNoHistorico() {
        String nomeSala = "Sem Sorteio V7 " + UUID.randomUUID().toString().substring(0, 6);

        Long salaId = given()
            .contentType(ContentType.JSON)
            .body(new SalaRequestDTO(
                nomeSala,
                "Nunca sorteada",
                OffsetDateTime.now(ZoneOffset.UTC).plusDays(2),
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
            .contentType(ContentType.JSON)
            .body(new ExcluirSalaRequestDTO("SenhaSegura123", null))
            .when()
            .post("/api/salas/{salaId}/excluir", salaId)
            .then()
            .statusCode(204);

        assertTrue(historicoSalaRepository.listarPorSalaOrigem(salaId).isEmpty());
        given()
            .when()
            .get("/api/historico")
            .then()
            .statusCode(200)
            .body("items.nomeSala", not(hasItem(nomeSala)));
    }

    @Test
    @TestSecurity(user = ADMIN_KC, roles = "ADMIN")
    void sorteioEmSalaDeModoDeTesteNuncaGravaNoHistorico() {
        Usuario admin = usuarioRepository.findByKeycloakId(ADMIN_KC).orElseThrow();
        var salaTeste = modoTesteService.iniciarModoTeste(admin);

        // Executa sorteio manual na sala de Modo de Teste
        sorteioService.executarManual(salaTeste.id(), new ExecutarSorteioRequestDTO(true), admin);

        assertTrue(
            historicoSalaRepository.listarPorSalaOrigem(salaTeste.id()).isEmpty(),
            "Sala de modo de teste nunca deve gerar historico_sala"
        );

        modoTesteService.sairDoModoTeste(salaTeste.id(), admin);
    }

    private List<HistoricoSala> listarSnapshotsNoBanco(Long salaId) {
        return QuarkusTransaction.requiringNew().call(() -> {
            historicoSalaRepository.getEntityManager().clear();
            return historicoSalaRepository.listarPorSalaOrigem(salaId);
        });
    }

    private void entrarNaSalaDireto(String kcId, String codigo) {
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u = usuarioRepository.findByKeycloakId(kcId).orElseThrow();
            br.unitins.amigosecreto.model.Sala sala = salaRepository.findByCodigoConvite(codigo).orElseThrow();
            br.unitins.amigosecreto.model.ParticipacaoSala ps = new br.unitins.amigosecreto.model.ParticipacaoSala();
            ps.setSala(sala);
            ps.setUsuario(u);
            ps.setPapelSala(br.unitins.amigosecreto.model.PapelSala.PARTICIPANTE);
            ps.setConfirmado(Boolean.TRUE);
            ps.setConfirmadoEm(OffsetDateTime.now(ZoneOffset.UTC));
            salaRepository.getEntityManager().persist(ps);
        });
    }

    private void garantirUsuario(
        String kcId,
        String nome,
        String email,
        PapelUsuario papel,
        String apelido,
        String dicas,
        String obs
    ) {
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u = usuarioRepository.findByKeycloakId(kcId).orElse(null);
            if (u == null) {
                u = new Usuario();
                u.setKeycloakId(kcId);
                u.setNomeCompleto(nome);
                u.setEmail(email);
                u.setPapel(papel);
                u.setPossuiSenhaLocal(true);
                usuarioRepository.persist(u);
            }
            Portfolio p = portfolioRepository.findByUsuarioId(u.getId()).orElse(null);
            if (p == null) {
                p = new Portfolio();
                p.setUsuario(u);
                p.setNomeExibicao(apelido);
                p.setDesejosPresente(dicas);
                p.setObservacoesExtras(obs);
                portfolioRepository.persist(p);
            }
        });
    }
}
