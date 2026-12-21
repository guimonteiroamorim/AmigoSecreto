package br.unitins.amigosecreto.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import br.unitins.amigosecreto.exception.UnauthorizedOperationException;
import br.unitins.amigosecreto.model.ConviteEmail;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusConvite;
import br.unitins.amigosecreto.model.StatusSala;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.ConviteEmailRepository;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.BffSessionStore;
import br.unitins.amigosecreto.security.GoogleClaims;
import br.unitins.amigosecreto.security.GoogleOAuthGateway;
import br.unitins.amigosecreto.security.GoogleOAuthStateStore;
import br.unitins.amigosecreto.security.KeycloakAuthGateway;
import br.unitins.amigosecreto.security.LoginRateLimitService;
import br.unitins.amigosecreto.security.TokenHashUtil;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class GoogleAuthIntegrationTest {

    @InjectMock
    GoogleOAuthGateway googleOAuthGateway;

    @InjectMock
    KeycloakAuthGateway keycloakAuthGateway;

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    SalaRepository salaRepository;

    @Inject
    ConviteEmailRepository conviteEmailRepository;

    @Inject
    GoogleOAuthStateStore stateStore;

    @Inject
    BffSessionStore sessionStore;

    @Inject
    LoginRateLimitService rateLimitService;

    @BeforeEach
    void limpar() {
        rateLimitService.limparTudo();
        stateStore.limparTudo();
        sessionStore.limparTudo();
        when(googleOAuthGateway.isConfigurado()).thenReturn(true);
        when(googleOAuthGateway.construirUrlAutorizacao(anyString()))
            .thenAnswer(inv -> "https://accounts.google.com/o/oauth2/v2/auth?state=" + inv.getArgument(0));
    }

    @Test
    void configPublicaDeveExporApenasFlagSeguraSemSegredos() {
        when(googleOAuthGateway.isConfigurado()).thenReturn(true);
        given()
            .when()
            .get("/api/auth/config")
            .then()
            .statusCode(200)
            .body("googleLoginEnabled", equalTo(true))
            .body(not(containsString("secret")))
            .body(not(containsString("keycloak")));

        when(googleOAuthGateway.isConfigurado()).thenReturn(false);
        given()
            .when()
            .get("/api/auth/config")
            .then()
            .statusCode(200)
            .body("googleLoginEnabled", equalTo(false));
    }

    @Test
    void novoUsuarioViaGoogleDeveCriarContaParticipanteEmitirCookieBffEImpedirAutopromocao() {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        String email = "novo.google." + sufixo + "@gmail.com";
        String googleSub = "gsub-" + sufixo;
        String kcId = "kc-google-" + sufixo;

        // Cria convite pendente para verificar atualizacao para CADASTRADO
        Long conviteId = criarConvitePendente(email);

        when(googleOAuthGateway.trocarCodigoEValidarIdToken("code-novo-" + sufixo))
            .thenReturn(new GoogleClaims(googleSub, email, "Ana Google", true));
        when(keycloakAuthGateway.criarUsuarioParticipante(eq("Ana Google"), eq(email), anyString()))
            .thenReturn(kcId);

        // 1. Iniciar OAuth emite cookie HttpOnly as_google_state e redireciona 303 para Google
        Response inicioResp = given()
            .redirects().follow(false)
            .when()
            .get("/api/auth/google/iniciar")
            .then()
            .statusCode(303)
            .header("Location", containsString("https://accounts.google.com/o/oauth2/v2/auth?state="))
            .cookie("as_google_state", notNullValue())
            .extract()
            .response();

        String stateCookie = inicioResp.getCookie("as_google_state");
        String location = inicioResp.getHeader("Location");
        String state = location.substring(location.indexOf("state=") + 6);

        // 2. Callback cria usuario + portfolio + emite cookie BFF HttpOnly (sem JWT no body)
        Response cbResp = given()
            .header("Accept", "application/json")
            .cookie("as_google_state", stateCookie)
            .queryParam("code", "code-novo-" + sufixo)
            .queryParam("state", state)
            .when()
            .get("/api/auth/google/callback")
            .then()
            .statusCode(200)
            .cookie("as_session", notNullValue())
            .body("email", equalTo(email))
            .body("papel", equalTo("PARTICIPANTE"))
            .body(not(containsString("access_token")))
            .body(not(containsString("id_token")))
            .extract()
            .response();

        String sessionCookie = cbResp.getCookie("as_session");
        assertNotNull(sessionCookie);

        // 3. Sessao BFF funciona em /api/auth/me e NAO permite acesso a rota ADMIN (protecao anti-autopromocao)
        given()
            .cookie("as_session", sessionCookie)
            .when()
            .get("/api/auth/me")
            .then()
            .statusCode(200)
            .body("email", equalTo(email))
            .body("papel", equalTo("PARTICIPANTE"));

        given()
            .cookie("as_session", sessionCookie)
            .when()
            .get("/api/admin/usuarios")
            .then()
            .statusCode(403);

        // 4. Verifica persistencia do google_sub e atualizacao do convite pendente
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u = usuarioRepository.findByGoogleSub(googleSub).orElseThrow();
            assertEquals(email, u.getEmail());
            assertEquals(PapelUsuario.PARTICIPANTE, u.getPapel());
            ConviteEmail convite = conviteEmailRepository.findById(conviteId);
            assertEquals(StatusConvite.CADASTRADO, convite.getStatus());
        });
    }

    @Test
    void deveVincularContaExistentePorEmailVerificadoERejeitarConflitoDeOutroGoogleSub() {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        String email = "existente." + sufixo + "@gmail.com";
        String googleSub1 = "gsub-vinc-" + sufixo;
        String googleSub2 = "gsub-outro-" + sufixo;

        // Cria usuario pre-existente sem google_sub
        Long usuarioId = QuarkusTransaction.requiringNew().call(() -> {
            Usuario u = new Usuario();
            u.setKeycloakId("kc-pre-" + sufixo);
            u.setNomeCompleto("Familiar Previo");
            u.setEmail(email);
            u.setPapel(PapelUsuario.PARTICIPANTE);
            usuarioRepository.persist(u);

            Portfolio p = new Portfolio();
            p.setUsuario(u);
            p.setNomeExibicao("Familiar Previo");
            portfolioRepository.persist(p);
            return u.getId();
        });

        // 1. Login Google com email_verified=true vincula google_sub com seguranca
        var st1 = stateStore.gerar();
        when(googleOAuthGateway.trocarCodigoEValidarIdToken("code-vinc"))
            .thenReturn(new GoogleClaims(googleSub1, email, "Familiar Previo", true));

        given()
            .header("Accept", "application/json")
            .cookie("as_google_state", st1.cookieHash())
            .queryParam("code", "code-vinc")
            .queryParam("state", st1.state())
            .when()
            .get("/api/auth/google/callback")
            .then()
            .statusCode(200)
            .cookie("as_session", notNullValue())
            .body("id", equalTo(usuarioId.intValue()));

        String subGravado = QuarkusTransaction.requiringNew().call(
            () -> usuarioRepository.findById(usuarioId).getGoogleSub()
        );
        assertEquals(googleSub1, subGravado);

        // 2. Outro google_sub tentando usar o mesmo e-mail -> 409 Conflict RFC 7807
        var st2 = stateStore.gerar();
        when(googleOAuthGateway.trocarCodigoEValidarIdToken("code-conflito"))
            .thenReturn(new GoogleClaims(googleSub2, email, "Outro", true));

        given()
            .header("Accept", "application/json")
            .cookie("as_google_state", st2.cookieHash())
            .queryParam("code", "code-conflito")
            .queryParam("state", st2.state())
            .when()
            .get("/api/auth/google/callback")
            .then()
            .statusCode(409)
            .contentType(containsString("application/problem+json"));
    }

    @Test
    void deveRejeitarEmailNaoVerificadoStateInvalidoEAudInvalidoComRfc7807() {
        // 1. State invalido / ausente -> 403 RFC 7807
        given()
            .header("Accept", "application/json")
            .queryParam("code", "qualquer")
            .queryParam("state", "state-forjado")
            .when()
            .get("/api/auth/google/callback")
            .then()
            .statusCode(403)
            .contentType(containsString("application/problem+json"));

        // 2. email_verified = false -> 403 RFC 7807
        var stUnverified = stateStore.gerar();
        when(googleOAuthGateway.trocarCodigoEValidarIdToken("code-unverified"))
            .thenReturn(new GoogleClaims("gsub-unver", "nao.verificado@gmail.com", "Nao Verificado", false));

        given()
            .header("Accept", "application/json")
            .cookie("as_google_state", stUnverified.cookieHash())
            .queryParam("code", "code-unverified")
            .queryParam("state", stUnverified.state())
            .when()
            .get("/api/auth/google/callback")
            .then()
            .statusCode(403)
            .contentType(containsString("application/problem+json"));

        // 3. Token/aud invalido retornado pelo validador -> 401 RFC 7807
        var stBadAud = stateStore.gerar();
        when(googleOAuthGateway.trocarCodigoEValidarIdToken("code-bad-aud"))
            .thenThrow(new UnauthorizedOperationException("Publico (aud) do token Google nao corresponde a esta aplicacao."));

        given()
            .header("Accept", "application/json")
            .cookie("as_google_state", stBadAud.cookieHash())
            .queryParam("code", "code-bad-aud")
            .queryParam("state", stBadAud.state())
            .when()
            .get("/api/auth/google/callback")
            .then()
            .statusCode(401)
            .contentType(containsString("application/problem+json"));
    }

    private Long criarConvitePendente(String email) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Usuario criador = usuarioRepository.findByKeycloakId("kc-admin-google-convite")
                .orElseGet(() -> {
                    Usuario u = new Usuario();
                    u.setKeycloakId("kc-admin-google-convite");
                    u.setNomeCompleto("Organizador Convite");
                    u.setEmail("org.google.convite@familia.local");
                    u.setPapel(PapelUsuario.ADMIN);
                    usuarioRepository.persist(u);
                    return u;
                });

            Sala sala = new Sala();
            sala.setNome("Sala Google " + UUID.randomUUID().toString().substring(0, 5));
            sala.setCodigoConvite(TokenHashUtil.gerarCodigoConvite());
            sala.setPrazoConfirmacao(OffsetDateTime.now(ZoneOffset.UTC).plusDays(5));
            sala.setStatus(StatusSala.ABERTA);
            sala.setCriadoPor(criador);
            salaRepository.persist(sala);

            ConviteEmail convite = new ConviteEmail();
            convite.setSala(sala);
            convite.setEmail(email);
            convite.setNomeSugerido("Ana Google");
            convite.setStatus(StatusConvite.PENDENTE);
            conviteEmailRepository.persist(convite);
            return convite.getId();
        });
    }
}
