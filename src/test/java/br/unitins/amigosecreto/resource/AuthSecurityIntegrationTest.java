package br.unitins.amigosecreto.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.unitins.amigosecreto.dto.EsqueciSenhaRequestDTO;
import br.unitins.amigosecreto.dto.LoginRequestDTO;
import br.unitins.amigosecreto.dto.RedefinirSenhaRequestDTO;
import br.unitins.amigosecreto.dto.RegisterRequestDTO;
import br.unitins.amigosecreto.model.TipoTokenAcao;
import br.unitins.amigosecreto.model.TokenAcaoConta;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.TokenAcaoContaRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.BffSessionStore;
import br.unitins.amigosecreto.security.KeycloakAuthGateway;
import br.unitins.amigosecreto.security.KeycloakClaims;
import br.unitins.amigosecreto.security.KeycloakTokenResult;
import br.unitins.amigosecreto.security.LoginRateLimitService;
import br.unitins.amigosecreto.security.TokenHashUtil;
import br.unitins.amigosecreto.service.AuthService;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class AuthSecurityIntegrationTest {

    @InjectMock
    KeycloakAuthGateway keycloakAuthGateway;

    @Inject
    BffSessionStore sessionStore;

    @Inject
    LoginRateLimitService rateLimitService;

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    TokenAcaoContaRepository tokenAcaoContaRepository;

    @Inject
    AuthService authService;

    @Inject
    MockMailbox mockMailbox;

    @BeforeEach
    void limparEstado() {
        sessionStore.limparTudo();
        rateLimitService.limparTudo();
        mockMailbox.clear();
    }

    @Test
    void fluxoLoginCookieHttpOnlyCsrfLogoutERateLimit() {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        String email = "ana." + sufixo + "@familia.local";
        String kcId = "kc-ana-" + sufixo;

        when(keycloakAuthGateway.criarUsuarioParticipante("Ana Silva", email, "SenhaForte123")).thenReturn(kcId);
        when(keycloakAuthGateway.loginComSenha(email, "SenhaForte123")).thenReturn(
            new KeycloakTokenResult(
                "jwt-secreto-nao-expor",
                "refresh-secreto-nao-expor",
                Instant.now().plusSeconds(300),
                new KeycloakClaims(kcId, email, "Ana Silva", Set.of("PARTICIPANTE"))
            )
        );

        // 1. Cadastro
        given()
            .contentType(ContentType.JSON)
            .body(new RegisterRequestDTO("Ana Silva", email, "SenhaForte123", "(63) 99999-1111"))
            .when()
            .post("/api/auth/register")
            .then()
            .statusCode(201)
            .body("email", equalTo(email))
            .body("papel", equalTo("PARTICIPANTE"));

        // 2. Login retorna cookie HttpOnly + SameSite=Lax e NAO expoe JWT no corpo
        Response loginResp = given()
            .contentType(ContentType.JSON)
            .body(new LoginRequestDTO(email, "SenhaForte123"))
            .when()
            .post("/api/auth/login");

        loginResp.then()
            .statusCode(200)
            .header("Cache-Control", containsString("no-store"))
            .header("Set-Cookie", containsString("HttpOnly"))
            .header("Set-Cookie", containsString("SameSite=Lax"))
            .body("email", equalTo(email))
            .body(not(containsString("jwt-secreto-nao-expor")))
            .body(not(containsString("refresh-secreto-nao-expor")));

        String sessionCookie = loginResp.getCookie("as_session");
        assertTrue(sessionCookie != null && !sessionCookie.isBlank());

        // 3. Acesso sem cookie -> 401 RFC 7807
        given()
            .when()
            .get("/api/auth/me")
            .then()
            .statusCode(401);

        // 4. Acesso com cookie -> 200
        given()
            .cookie("as_session", sessionCookie)
            .when()
            .get("/api/auth/me")
            .then()
            .statusCode(200)
            .body("email", equalTo(email));

        // 5. Protecao CSRF: mutacao com cookie SEM X-Requested-With -> 403 RFC 7807
        given()
            .cookie("as_session", sessionCookie)
            .contentType(ContentType.JSON)
            .body("{\"nomeExibicao\":\"Ana\",\"desejosPresente\":\"Livros\"}")
            .when()
            .put("/api/portfolio/meu")
            .then()
            .statusCode(403)
            .contentType(containsString("application/problem+json"))
            .body("status", equalTo(403));

        // 6. Protecao CSRF: Origin nao autorizado -> 403
        given()
            .cookie("as_session", sessionCookie)
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Origin", "https://evil.example.com")
            .contentType(ContentType.JSON)
            .body("{\"nomeExibicao\":\"Ana\",\"desejosPresente\":\"Livros\"}")
            .when()
            .put("/api/portfolio/meu")
            .then()
            .statusCode(403);

        // 7. Mutacao com cookie + X-Requested-With + Origin permitido -> 200
        given()
            .cookie("as_session", sessionCookie)
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Origin", "http://localhost:4200")
            .contentType(ContentType.JSON)
            .body("{\"nomeExibicao\":\"Ana\",\"desejosPresente\":\"Livros\"}")
            .when()
            .put("/api/portfolio/meu")
            .then()
            .statusCode(200)
            .body("desejosPresente", equalTo("Livros"));

        // 8. Logout invalida sessao
        given()
            .cookie("as_session", sessionCookie)
            .header("X-Requested-With", "XMLHttpRequest")
            .when()
            .post("/api/auth/logout")
            .then()
            .statusCode(204);

        given()
            .cookie("as_session", sessionCookie)
            .when()
            .get("/api/auth/me")
            .then()
            .statusCode(401);

        // 9. Rate limit no login -> 429 + Retry-After
        rateLimitService.limparTudo();
        for (int i = 0; i < 10; i++) {
            given()
                .contentType(ContentType.JSON)
                .body(new LoginRequestDTO(email, "SenhaForte123"))
                .when()
                .post("/api/auth/login")
                .then()
                .statusCode(200);
        }
        given()
            .contentType(ContentType.JSON)
            .body(new LoginRequestDTO(email, "SenhaForte123"))
            .when()
            .post("/api/auth/login")
            .then()
            .statusCode(429)
            .contentType(containsString("application/problem+json"))
            .header("Retry-After", notNullValue());
    }

    @Test
    void resetSenhaSha256UsoUnicoConcorrenteEAntiEnumeracao() throws Exception {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        String email = "carlos." + sufixo + "@familia.local";
        String kcId = "kc-carlos-" + sufixo;

        when(keycloakAuthGateway.criarUsuarioParticipante("Carlos Lima", email, "SenhaInicial123")).thenReturn(kcId);
        authService.registrar(new RegisterRequestDTO("Carlos Lima", email, "SenhaInicial123", "(63) 99999-2222"));

        // 1. E-mail inexistente retorna 202 neutro (anti-enumeracao) e nao envia e-mail
        given()
            .contentType(ContentType.JSON)
            .body(new EsqueciSenhaRequestDTO("naoexiste." + sufixo + "@familia.local"))
            .when()
            .post("/api/auth/esqueci-senha")
            .then()
            .statusCode(202);
        assertEquals(0, mockMailbox.getTotalMessagesSent());

        // 2. E-mail existente envia link para tela do Angular (nunca Keycloak)
        given()
            .contentType(ContentType.JSON)
            .body(new EsqueciSenhaRequestDTO(email))
            .when()
            .post("/api/auth/esqueci-senha")
            .then()
            .statusCode(202);

        List<Mail> sent = mockMailbox.getMailsSentTo(email);
        assertEquals(1, sent.size());
        String corpo = sent.get(0).getText();
        assertTrue(corpo.contains("http://localhost:4200/redefinir-senha?token="));
        assertFalse(corpo.contains("/realms/"));

        int idx = corpo.indexOf("token=") + "token=".length();
        int fim = corpo.indexOf('\n', idx);
        String rawToken = (fim > 0 ? corpo.substring(idx, fim) : corpo.substring(idx)).trim();

        // Verifica que apenas o hash SHA-256 foi salvo no banco
        String hashEsperado = TokenHashUtil.sha256Hex(rawToken);
        assertTrue(tokenAcaoContaRepository.findByTokenHash(hashEsperado).isPresent());

        // 3. Consumo concorrente duplo: exatamente 1 vence, o outro falha
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Callable<Boolean> tentativa = () -> {
            try {
                authService.redefinirSenha(new RedefinirSenhaRequestDTO(rawToken, "NovaSenhaSegura123"));
                return true;
            } catch (Exception ex) {
                return false;
            }
        };
        Future<Boolean> f1 = pool.submit(tentativa);
        Future<Boolean> f2 = pool.submit(tentativa);
        pool.shutdown();

        int sucessos = (f1.get() ? 1 : 0) + (f2.get() ? 1 : 0);
        assertEquals(1, sucessos, "Apenas uma requisicao concorrente deve conseguir consumir o token");

        // 4. Token expirado e rejeitado com 400 RFC 7807
        String tokenExpirado = TokenHashUtil.gerarTokenSeguro256Bits();
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u = usuarioRepository.findByEmailIgnoreCase(email).orElseThrow();
            TokenAcaoConta t = new TokenAcaoConta();
            t.setUsuario(u);
            t.setTipo(TipoTokenAcao.REDEFINICAO_SENHA);
            t.setTokenHash(TokenHashUtil.sha256Hex(tokenExpirado));
            t.setExpiraEm(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(5));
            tokenAcaoContaRepository.persist(t);
        });

        given()
            .contentType(ContentType.JSON)
            .body(new RedefinirSenhaRequestDTO(tokenExpirado, "OutraSenha123"))
            .when()
            .post("/api/auth/redefinir-senha")
            .then()
            .statusCode(400)
            .contentType(containsString("application/problem+json"));
    }

    @Test
    void deveExecutarRollbackCompensatorioNoKeycloakSePersistenciaPostgresFalhar() {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        String kcIdDuplicado = "kc-existente-" + sufixo;
        String email1 = "primeiro." + sufixo + "@familia.local";
        String email2 = "segundo." + sufixo + "@familia.local";

        // Cria usuario 1 com kcIdDuplicado
        when(keycloakAuthGateway.criarUsuarioParticipante("Primeiro", email1, "SenhaForte123")).thenReturn(kcIdDuplicado);
        authService.registrar(new RegisterRequestDTO("Primeiro", email1, "SenhaForte123", "(63) 99999-3333"));

        // Forca conflito de unique keycloak_id no Postgres ao cadastrar usuario 2
        when(keycloakAuthGateway.criarUsuarioParticipante("Segundo", email2, "SenhaForte123")).thenReturn(kcIdDuplicado);
        assertThrows(RuntimeException.class, () ->
            authService.registrar(new RegisterRequestDTO("Segundo", email2, "SenhaForte123", "(63) 99999-4444"))
        );

        // Deve ter acionado exclusao compensatoria no Keycloak
        verify(keycloakAuthGateway).excluirUsuario(kcIdDuplicado);
        assertTrue(usuarioRepository.findByEmailIgnoreCase(email2).isEmpty());
    }
}
