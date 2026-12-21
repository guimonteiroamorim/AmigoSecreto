package br.unitins.amigosecreto.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import br.unitins.amigosecreto.dto.AtualizarTelefoneRequestDTO;
import br.unitins.amigosecreto.dto.ConfiguracaoLembreteRequestDTO;
import br.unitins.amigosecreto.dto.ConviteItemRequestDTO;
import br.unitins.amigosecreto.dto.ConvitesLoteRequestDTO;
import br.unitins.amigosecreto.dto.DisparoLembreteRequestDTO;
import br.unitins.amigosecreto.dto.EntrarSalaRequestDTO;
import br.unitins.amigosecreto.dto.RegisterRequestDTO;
import br.unitins.amigosecreto.dto.SalaRequestDTO;
import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.CategoriaDestinatarioLembrete;
import br.unitins.amigosecreto.model.ModoEnvioLembrete;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.AuditoriaEventoRepository;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.KeycloakAuthGateway;
import br.unitins.amigosecreto.security.LoginRateLimitService;
import br.unitins.amigosecreto.service.LembreteService;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class TelefoneEConfigLembretesIntegrationTest {

    private static final String ADMIN_KC = "kc-admin-lembrete-v3";
    private static final String PENDENTE_KC = "kc-pendente-lembrete-v3";
    private static final String CONFIRMADO_KC = "kc-confirmado-lembrete-v3";

    @InjectMock
    KeycloakAuthGateway keycloakAuthGateway;

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    AuditoriaEventoRepository auditoriaEventoRepository;

    @Inject
    LembreteService lembreteService;

    @Inject
    br.unitins.amigosecreto.service.SalaService salaService;

    @Inject
    br.unitins.amigosecreto.service.ParticipacaoService participacaoService;

    @Inject
    br.unitins.amigosecreto.repository.ParticipacaoSalaRepository participacaoSalaRepository;

    @Inject
    LoginRateLimitService rateLimitService;

    @Inject
    MockMailbox mockMailbox;

    @BeforeEach
    void preparar() {
        rateLimitService.limparTudo();
        mockMailbox.clear();
        garantirUsuario(ADMIN_KC, "Admin Lembrete", "admin.v3@familia.local", "+5563999990001", PapelUsuario.ADMIN);
        garantirUsuario(PENDENTE_KC, "Tio Pendente", "pendente.v3@familia.local", "+5563999990002", PapelUsuario.PARTICIPANTE);
        garantirUsuario(CONFIRMADO_KC, "Tia Confirmada", "confirmada.v3@familia.local", "+5563999990003", PapelUsuario.PARTICIPANTE);
    }

    @Test
    void cadastroDeveValidarTelefoneObrigatorioENormalizarE164() {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        String email = "maria." + sufixo + "@familia.local";
        String kcId = "kc-maria-" + sufixo;
        when(keycloakAuthGateway.criarUsuarioParticipante("Maria Souza", email, "SenhaForte123")).thenReturn(kcId);

        // Sem telefone -> 400
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequestDTO("Maria Souza", email, "SenhaForte123", ""))
            .when()
            .post("/api/auth/register")
            .then()
            .statusCode(400);

        // Telefone invalido -> 400
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequestDTO("Maria Souza", email, "SenhaForte123", "123"))
            .when()
            .post("/api/auth/register")
            .then()
            .statusCode(400);

        // Telefone valido mascarado -> 201 com E.164 e formatado
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequestDTO("Maria Souza", email, "SenhaForte123", "(63) 99888-7766"))
            .when()
            .post("/api/auth/register")
            .then()
            .statusCode(201)
            .body("telefone", equalTo("+5563998887766"))
            .body("telefoneFormatado", equalTo("(63) 99888-7766"));
    }

    @Test
    @TestSecurity(user = PENDENTE_KC, roles = "PARTICIPANTE")
    void usuarioAutenticadoPodeAtualizarProprioTelefone() {
        given()
            .contentType(ContentType.JSON)
            .body(new AtualizarTelefoneRequestDTO("(63) 99111-2233"))
            .when()
            .patch("/api/auth/me/telefone")
            .then()
            .statusCode(200)
            .body("telefone", equalTo("+5563991112233"))
            .body("telefoneFormatado", equalTo("(63) 99111-2233"));
    }

    @Test
    @TestSecurity(user = ADMIN_KC, roles = "ADMIN")
    void privacidadeTelefoneCrudConfigLembretesFilaWhatsappESchedulerManual() {
        OffsetDateTime prazo = OffsetDateTime.now(ZoneOffset.UTC).plusDays(3);
        var salaResp = given()
            .contentType(ContentType.JSON)
            .body(new SalaRequestDTO(
                "Natal Config " + UUID.randomUUID().toString().substring(0, 5),
                "Teste lembretes",
                prazo,
                3,
                "7,3,1"
            ))
            .when()
            .post("/api/salas")
            .then()
            .statusCode(201)
            .extract();

        Long salaId = salaResp.jsonPath().getLong("id");
        String codigo = salaResp.jsonPath().getString("codigoConvite");

        // Convite sem conta com telefone + sem telefone
        given()
            .contentType(ContentType.JSON)
            .body(new ConvitesLoteRequestDTO(List.of(
                new ConviteItemRequestDTO("semconta1@familia.local", "Primo Com Zap", "(63) 99777-6655"),
                new ConviteItemRequestDTO("semconta2@familia.local", "Primo Sem Zap", null)
            )))
            .when()
            .post("/api/salas/{id}/convites", salaId)
            .then()
            .statusCode(201)
            .body("$", hasSize(2));

        // Entra pendente e confirmado na sala
        entrarNaSala(salaId, codigo, PENDENTE_KC, false);
        entrarNaSala(salaId, codigo, CONFIRMADO_KC, true);

        // 1. Privacidade: /portfolios NAO vaza telefone nem email
        given()
            .when()
            .get("/api/salas/{id}/portfolios", salaId)
            .then()
            .statusCode(200)
            .body(not(containsString("999990002")))
            .body(not(containsString("999990003")))
            .body(not(containsString("pendente.v3@familia.local")))
            .body(not(containsString("\"telefone\"")));

        // 2. GET configuracao default + status honesto dos canais
        given()
            .when()
            .get("/api/salas/{id}/lembretes/configuracao", salaId)
            .then()
            .statusCode(200)
            .body("ativo", equalTo(true))
            .body("modoEnvio", equalTo("AMBOS"))
            .body("canalWhatsapp", equalTo(true))
            .body("canalEmail", equalTo(false))
            .body("notificarPendentes", equalTo(true))
            .body("notificarConvidadosSemConta", equalTo(true))
            .body("notificarConfirmados", equalTo(true))
            .body("provedorWhatsappAtivo", equalTo(false))
            .body("statusCanais.modoEmail", equalTo("MOCK_TEST"))
            .body("statusCanais.emailEntregaReal", equalTo(false))
            .body("statusCanais.whatsappAutomaticoAtivo", equalTo(false));

        given()
            .when()
            .get("/api/salas/{id}/lembretes/status-canais", salaId)
            .then()
            .statusCode(200)
            .body("modoEmail", equalTo("MOCK_TEST"))
            .body("emailEntregaReal", equalTo(false))
            .body("provedorWhatsapp", equalTo("DISABLED"))
            .body("whatsappAutomaticoAtivo", equalTo(false));

        // 3. PUT configuracao -> modo MANUAL + auditoria
        given()
            .contentType(ContentType.JSON)
            .body(new ConfiguracaoLembreteRequestDTO(
                true,
                ModoEnvioLembrete.MANUAL,
                true,
                true,
                true,
                false,
                true,
                "5,3,1",
                "08:30",
                "Oi {nome}, sala {sala} codigo {codigo} ate {prazo}"
            ))
            .when()
            .put("/api/salas/{id}/lembretes/configuracao", salaId)
            .then()
            .statusCode(200)
            .body("modoEnvio", equalTo("MANUAL"))
            .body("diasAntesPrazo", equalTo("5,3,1"))
            .body("horarioEnvio", equalTo("08:30"))
            .body("notificarConfirmados", equalTo(true));

        assertTrue(auditoriaEventoRepository.listarPorSala(salaId, 0, 20).stream()
            .anyMatch(e -> e.getAcao() == AcaoAuditoria.CONFIGURAR_LEMBRETES));

        // 4. Scheduler NAO dispara em modo MANUAL
        mockMailbox.clear();
        lembreteService.processarLembretesAgendados(prazo.minusDays(3).withHour(14));
        assertEquals(0, mockMailbox.getTotalMessagesSent(), "Modo MANUAL nao deve ser disparado pelo scheduler");

        // 5. Fila WhatsApp com filtro de publico-alvo
        given()
            .queryParam("publicoAlvo", "PENDENTE")
            .when()
            .get("/api/salas/{id}/lembretes/whatsapp-fila", salaId)
            .then()
            .statusCode(200)
            .body("$", hasSize(1))
            .body("[0].categoria", equalTo("PENDENTE"))
            .body("[0].linkWhatsapp", startsWith("https://wa.me/5563999990002?text="))
            .body("[0].mensagemPronta", containsString("Tio Pendente"));

        given()
            .queryParam("publicoAlvo", "SEM_CONTA")
            .when()
            .get("/api/salas/{id}/lembretes/whatsapp-fila", salaId)
            .then()
            .statusCode(200)
            .body("$", hasSize(2))
            .body("find { it.email == 'semconta1@familia.local' }.linkWhatsapp", startsWith("https://wa.me/5563997776655?text="))
            .body("find { it.email == 'semconta2@familia.local' }.linkWhatsapp", nullValue());

        // CONFIRMADO contem o criador (ADMIN_KC) + CONFIRMADO_KC = 2
        given()
            .queryParam("publicoAlvo", "CONFIRMADO")
            .when()
            .get("/api/salas/{id}/lembretes/whatsapp-fila", salaId)
            .then()
            .statusCode(200)
            .body("$", hasSize(2))
            .body("[0].categoria", equalTo("CONFIRMADO"));

        // 6. Disparo manual com WhatsApp DISABLED nao finge envio automatico e retorna fila wa.me + ignorados
        mockMailbox.clear();
        given()
            .contentType(ContentType.JSON)
            .body(new DisparoLembreteRequestDTO(
                List.of(CategoriaDestinatarioLembrete.PENDENTE, CategoriaDestinatarioLembrete.CONFIRMADO),
                true,
                true,
                null
            ))
            .when()
            .post("/api/salas/{id}/lembretes/disparar", salaId)
            .then()
            .statusCode(200)
            .body("totalParticipantesNotificados", equalTo(1))
            .body("totalConfirmadosNotificados", equalTo(2))
            .body("totalWhatsappEnviados", equalTo(0))
            .body("totalWhatsappPendentesManual", equalTo(3))
            .body("totalIgnorados", equalTo(0))
            .body("provedorWhatsappAtivo", equalTo(false))
            .body("emailEntregaReal", equalTo(false))
            .body("filaWhatsapp", hasSize(3));

        assertEquals(1, mockMailbox.getMailsSentTo("pendente.v3@familia.local").size());
        assertEquals(1, mockMailbox.getMailsSentTo("confirmada.v3@familia.local").size());
        assertEquals(1, mockMailbox.getMailsSentTo("admin.v3@familia.local").size());
        assertEquals(0, mockMailbox.getMailsSentTo("semconta1@familia.local").size());

        // 7. Entrar na sala com codigo ja confirma automaticamente, e sair da sala antes do sorteio funciona
        String novoKc = "kc-auto-confirm-" + UUID.randomUUID().toString().substring(0, 6);
        garantirUsuario(novoKc, "Auto Confirm", "autoconf@familia.local", "+5563999990099", PapelUsuario.PARTICIPANTE);
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u = usuarioRepository.findByKeycloakId(novoKc).orElseThrow();
            var dto = salaService.entrarComCodigo(new EntrarSalaRequestDTO(codigo), u);
            assertTrue(Boolean.TRUE.equals(dto.usuarioConfirmado()), "Entrar na sala deve confirmar automaticamente");
            participacaoService.sairDaSala(salaId, u);
            var ps = participacaoSalaRepository.findBySalaEUsuario(salaId, u.getId()).orElseThrow();
            assertEquals(false, ps.isAtivo());
        });
    }

    private void entrarNaSala(Long salaId, String codigo, String kcId, boolean confirmar) {
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u = usuarioRepository.findByKeycloakId(kcId).orElseThrow();
            salaService.entrarComCodigo(new EntrarSalaRequestDTO(codigo), u);
            if (!confirmar) {
                var ps = participacaoSalaRepository.findBySalaEUsuario(salaId, u.getId()).orElseThrow();
                ps.setConfirmado(false);
                ps.setConfirmadoEm(null);
            }
        });
    }

    private void garantirUsuario(String kcId, String nome, String email, String telefone, PapelUsuario papel) {
        QuarkusTransaction.requiringNew().run(() -> {
            var existente = usuarioRepository.findByKeycloakId(kcId);
            if (existente.isPresent()) {
                existente.get().setTelefone(telefone);
                return;
            }
            Usuario u = new Usuario();
            u.setKeycloakId(kcId);
            u.setNomeCompleto(nome);
            u.setEmail(email);
            u.setTelefone(telefone);
            u.setPapel(papel);
            usuarioRepository.persist(u);

            Portfolio p = new Portfolio();
            p.setUsuario(u);
            p.setNomeExibicao(nome);
            p.setDesejosPresente("Livros e cafe");
            portfolioRepository.persist(p);
        });
    }
}
