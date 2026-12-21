package br.unitins.amigosecreto.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import br.unitins.amigosecreto.dto.EntrarSalaRequestDTO;
import br.unitins.amigosecreto.dto.ExecutarSorteioRequestDTO;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusSala;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.repository.SorteioParRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.TokenHashUtil;
import br.unitins.amigosecreto.service.EmailNotificacaoServiceImpl;
import br.unitins.amigosecreto.service.SorteioConcluidoEvent;
import br.unitins.amigosecreto.service.SorteioService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.mockito.InjectSpy;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class ParticipanteSorteioESmtpResilienciaTest {

    private static final String ADMIN_KC = "kc-admin-res";
    private static final String P1_KC = "kc-p1-res";
    private static final String P2_KC = "kc-p2-res";
    private static final String P3_KC = "kc-p3-res";
    private static final String NOVO_KC = "kc-novo-res";

    @InjectSpy
    EmailNotificacaoServiceImpl emailNotificacaoService;

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    SalaRepository salaRepository;

    @Inject
    SorteioParRepository sorteioParRepository;

    @Inject
    SorteioService sorteioService;

    private Long salaId;
    private String codigoConvite;
    private Long adminId;
    private Long p1Id;

    @BeforeEach
    void setup() {
        adminId = garantirUsuario(ADMIN_KC, "Admin Res", "admin.res@familia.local", PapelUsuario.ADMIN);
        p1Id = garantirUsuario(P1_KC, "Participante Um", "p1.res@familia.local", PapelUsuario.PARTICIPANTE);
        Long p2Id = garantirUsuario(P2_KC, "Participante Dois", "p2.res@familia.local", PapelUsuario.PARTICIPANTE);
        Long p3Id = garantirUsuario(P3_KC, "Participante Tres", "p3.res@familia.local", PapelUsuario.PARTICIPANTE);
        garantirUsuario(NOVO_KC, "Familiar Tardio", "novo.res@familia.local", PapelUsuario.PARTICIPANTE);

        codigoConvite = TokenHashUtil.gerarCodigoConvite();
        salaId = QuarkusTransaction.requiringNew().call(() -> {
            Sala s = new Sala();
            s.setNome("Sala Resiliencia");
            s.setCodigoConvite(codigoConvite);
            s.setPrazoConfirmacao(OffsetDateTime.now(ZoneOffset.UTC).plusDays(2));
            s.setStatus(StatusSala.ABERTA);
            s.setCriadoPor(usuarioRepository.findById(adminId));
            salaRepository.persist(s);

            for (Long uid : new Long[] {p1Id, p2Id, p3Id}) {
                ParticipacaoSala ps = new ParticipacaoSala();
                ps.setSala(s);
                ps.setUsuario(usuarioRepository.findById(uid));
                ps.setConfirmado(true);
                ps.setConfirmadoEm(OffsetDateTime.now(ZoneOffset.UTC));
                salaRepository.getEntityManager().persist(ps);
            }
            return s.getId();
        });
    }

    @Test
    @TestSecurity(user = P1_KC, roles = "PARTICIPANTE")
    void participanteRecebe409AntesDoSorteioEAposSorteioVeApenasSeuAmigoMesmoSeSmtpFalhar() {
        // 1. Antes do sorteio -> 409 RFC 7807
        given()
            .when()
            .get("/api/salas/{id}/sorteio/meu", salaId)
            .then()
            .statusCode(409)
            .contentType(containsString("application/problem+json"));

        // 2. Forca falha total no envio de e-mail pos-commit: sorteio NAO deve sofrer rollback
        doThrow(new RuntimeException("SMTP indisponivel"))
            .when(emailNotificacaoService)
            .aoConcluirSorteio(any(SorteioConcluidoEvent.class));

        Usuario admin = usuarioRepository.findById(adminId);
        sorteioService.executarManual(salaId, new ExecutarSorteioRequestDTO(true), admin);

        // Sorteio permanece salvo e com status SORTEADA apesar da falha SMTP
        StatusSala statusAtual = QuarkusTransaction.requiringNew().call(() -> salaRepository.findById(salaId).getStatus());
        assertEquals(StatusSala.SORTEADA, statusAtual);
        assertEquals(3, sorteioParRepository.listarAtivosPorSala(salaId).size());

        // 3. Participante P1 consulta /meu -> 200 com seu amigo sorteado (nunca ele mesmo)
        Long amigoId = given()
            .when()
            .get("/api/salas/{id}/sorteio/meu", salaId)
            .then()
            .statusCode(200)
            .header("Cache-Control", containsString("no-store"))
            .body("rodada", equalTo(1))
            .body("amigoUsuarioId", notNullValue())
            .extract()
            .jsonPath()
            .getLong("amigoUsuarioId");

        assertNotEquals(p1Id, amigoId);
    }

    @Test
    @TestSecurity(user = NOVO_KC, roles = "PARTICIPANTE")
    void deveBloquearEntradaEmSalaJaSorteadaCom409ECodigoInvalidoCom404() {
        // Codigo inexistente -> 404 RFC 7807
        given()
            .contentType(ContentType.JSON)
            .body(new EntrarSalaRequestDTO("XXXX-0000-YYYY"))
            .when()
            .post("/api/salas/entrar")
            .then()
            .statusCode(404)
            .contentType(containsString("application/problem+json"));

        // Marca sala como SORTEADA e tenta entrar com codigo valido -> 409 RFC 7807
        QuarkusTransaction.requiringNew().run(() -> {
            Sala s = salaRepository.findById(salaId);
            s.setStatus(StatusSala.SORTEADA);
        });

        given()
            .contentType(ContentType.JSON)
            .body(new EntrarSalaRequestDTO(codigoConvite))
            .when()
            .post("/api/salas/entrar")
            .then()
            .statusCode(409)
            .contentType(containsString("application/problem+json"));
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
