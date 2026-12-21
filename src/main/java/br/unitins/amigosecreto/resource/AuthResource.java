package br.unitins.amigosecreto.resource;

import br.unitins.amigosecreto.dto.AtualizarTelefoneRequestDTO;
import br.unitins.amigosecreto.dto.AuthConfigResponseDTO;
import br.unitins.amigosecreto.dto.EsqueciSenhaRequestDTO;
import br.unitins.amigosecreto.dto.LoginRequestDTO;
import br.unitins.amigosecreto.dto.MensagemResponseDTO;
import br.unitins.amigosecreto.dto.RedefinirSenhaRequestDTO;
import br.unitins.amigosecreto.dto.RegisterRequestDTO;
import br.unitins.amigosecreto.dto.UsuarioMeResponseDTO;
import br.unitins.amigosecreto.exception.ConflictException;
import br.unitins.amigosecreto.exception.ForbiddenOperationException;
import br.unitins.amigosecreto.exception.UnauthorizedOperationException;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.TipoTutorial;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.security.LoginRateLimitService;
import br.unitins.amigosecreto.security.UsuarioAutenticadoService;
import br.unitins.amigosecreto.service.AuthService;
import io.quarkus.security.Authenticated;
import io.vertx.core.http.HttpServerRequest;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.NewCookie;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@Path("/api/auth")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AuthResource {

    @Inject
    AuthService authService;

    @Inject
    UsuarioAutenticadoService usuarioAutenticadoService;

    @Inject
    LoginRateLimitService rateLimitService;

    private static final String GOOGLE_STATE_COOKIE = "as_google_state";

    @ConfigProperty(name = "app.security.cookie.name", defaultValue = "as_session")
    String cookieName;

    @ConfigProperty(name = "app.security.cookie.path", defaultValue = "/api")
    String cookiePath;

    @ConfigProperty(name = "app.security.cookie.secure", defaultValue = "true")
    boolean cookieSecure;

    @ConfigProperty(name = "app.security.cookie.same-site", defaultValue = "Lax")
    String cookieSameSite;

    @ConfigProperty(name = "app.security.session.max-lifespan-seconds", defaultValue = "86400")
    int sessionMaxAgeSeconds;

    @ConfigProperty(name = "app.frontend.url", defaultValue = "http://localhost:4200")
    String frontendUrl;

    @GET
    @Path("/config")
    @PermitAll
    public AuthConfigResponseDTO config() {
        return authService.obterConfiguracaoPublica();
    }

    @GET
    @Path("/google/iniciar")
    @PermitAll
    public Response iniciarGoogle(@Context HttpServerRequest request, @Context HttpHeaders headers) {
        rateLimitService.verificarLogin(rateLimitService.extrairIpCliente(request));
        try {
            AuthService.InicioGoogleOAuth inicio = authService.iniciarLoginGoogle();
            NewCookie stateCookie = montarCookieGoogleState(inicio.stateCookieHash(), 600);
            return Response.seeOther(URI.create(inicio.authorizationUrl()))
                .cookie(stateCookie)
                .build();
        } catch (ConflictException ex) {
            if (prefereJson(headers)) {
                throw ex;
            }
            return Response.seeOther(URI.create(urlFrontend("/login?googleError=nao_configurado"))).build();
        }
    }

    @GET
    @Path("/google/callback")
    @PermitAll
    public Response callbackGoogle(
        @QueryParam("code") String code,
        @QueryParam("state") String state,
        @QueryParam("error") String oauthError,
        @CookieParam(GOOGLE_STATE_COOKIE) String stateCookieHash,
        @Context HttpServerRequest request,
        @Context HttpHeaders headers
    ) {
        rateLimitService.verificarLogin(rateLimitService.extrairIpCliente(request));
        NewCookie clearState = montarCookieGoogleState("", 0);
        boolean jsonMode = prefereJson(headers);

        if (oauthError != null && !oauthError.isBlank()) {
            if (jsonMode) {
                throw new UnauthorizedOperationException("Login com Google cancelado ou recusado.");
            }
            return Response.seeOther(URI.create(urlFrontend("/login?googleError=cancelado")))
                .cookie(clearState)
                .build();
        }

        try {
            AuthService.ResultadoLogin resultado = authService.autenticarComGoogle(code, state, stateCookieHash);
            NewCookie sessionCookie = montarCookieSessao(resultado.session().sessionId(), sessionMaxAgeSeconds);

            if (jsonMode) {
                return Response.ok(resultado.usuario())
                    .cookie(clearState, sessionCookie)
                    .build();
            }

            boolean semTelefone = resultado.usuario().telefone() == null || resultado.usuario().telefone().isBlank();
            String destino = resultado.usuario().papel() == PapelUsuario.ADMIN
                ? (semTelefone ? "/admin/visao-geral?completarTelefone=1" : "/admin/visao-geral")
                : (semTelefone ? "/salas?completarTelefone=1" : "/salas");

            return Response.seeOther(URI.create(urlFrontend(destino)))
                .cookie(clearState, sessionCookie)
                .build();
        } catch (ForbiddenOperationException | ConflictException | UnauthorizedOperationException ex) {
            if (jsonMode) {
                throw ex;
            }
            String codigo = ex instanceof ConflictException
                ? "conflito_conta"
                : (ex.getMessage() != null && ex.getMessage().toLowerCase().contains("verificado")
                    ? "email_nao_verificado"
                    : (ex.getMessage() != null && ex.getMessage().toLowerCase().contains("desativada")
                        ? "conta_desativada"
                        : "falha_validacao"));
            return Response.seeOther(URI.create(urlFrontend("/login?googleError=" + URLEncoder.encode(codigo, StandardCharsets.UTF_8))))
                .cookie(clearState)
                .build();
        }
    }

    @POST
    @Path("/register")
    @PermitAll
    public Response registrar(@Valid RegisterRequestDTO dto, @Context HttpServerRequest request) {
        rateLimitService.verificarRegistro(rateLimitService.extrairIpCliente(request));
        UsuarioMeResponseDTO criado = authService.registrar(dto);
        return Response.status(Response.Status.CREATED).entity(criado).build();
    }

    @POST
    @Path("/login")
    @PermitAll
    public Response login(@Valid LoginRequestDTO dto, @Context HttpServerRequest request) {
        String ip = rateLimitService.extrairIpCliente(request);
        rateLimitService.verificarLogin(ip);
        AuthService.ResultadoLogin resultado = authService.autenticar(dto);

        NewCookie cookie = montarCookieSessao(resultado.session().sessionId(), sessionMaxAgeSeconds);
        // Nunca retornar JWT no body nem em headers; apenas cookie HttpOnly + perfil basico
        return Response.ok(resultado.usuario())
            .cookie(cookie)
            .build();
    }

    @POST
    @Path("/logout")
    @Consumes(MediaType.WILDCARD)
    @PermitAll
    public Response logout(@Context HttpHeaders headers) {
        String sessionId = usuarioAutenticadoService.getSessionIdAtual().orElseGet(() -> {
            if (headers != null && headers.getCookies() != null && headers.getCookies().get(cookieName) != null) {
                return headers.getCookies().get(cookieName).getValue();
            }
            return null;
        });
        authService.logout(sessionId);
        NewCookie clearCookie = montarCookieSessao("", 0);
        return Response.noContent().cookie(clearCookie).build();
    }

    @GET
    @Path("/me")
    @Authenticated
    public UsuarioMeResponseDTO me() {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return authService.buscarPerfilAtual(usuario);
    }

    @PATCH
    @Path("/me/telefone")
    @Authenticated
    public UsuarioMeResponseDTO atualizarMeuTelefone(@Valid AtualizarTelefoneRequestDTO dto) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return authService.atualizarMeuTelefone(usuario, dto);
    }

    @POST
    @Path("/me/tutorial/{tipo}/concluir")
    @Consumes(MediaType.WILDCARD)
    @Authenticated
    public UsuarioMeResponseDTO concluirTutorial(@PathParam("tipo") String tipo) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return authService.concluirTutorial(usuario, TipoTutorial.parse(tipo));
    }

    @DELETE
    @Path("/me/tutorial/{tipo}/resetar")
    @Consumes(MediaType.WILDCARD)
    @Authenticated
    public UsuarioMeResponseDTO resetarTutorial(@PathParam("tipo") String tipo) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return authService.resetarTutorial(usuario, TipoTutorial.parse(tipo));
    }

    @POST
    @Path("/esqueci-senha")
    @PermitAll
    public Response esqueciSenha(@Valid EsqueciSenhaRequestDTO dto, @Context HttpServerRequest request) {
        rateLimitService.verificarResetSenha(rateLimitService.extrairIpCliente(request));
        authService.solicitarRedefinicaoSenha(dto);
        // Resposta sempre neutra 202 (anti-enumeracao de contas)
        return Response.accepted(
            new MensagemResponseDTO("Se o e-mail estiver cadastrado, enviaremos instrucoes para redefinir sua senha.")
        ).build();
    }

    @POST
    @Path("/redefinir-senha")
    @PermitAll
    public Response redefinirSenha(@Valid RedefinirSenhaRequestDTO dto, @Context HttpServerRequest request) {
        rateLimitService.verificarResetSenha(rateLimitService.extrairIpCliente(request));
        authService.redefinirSenha(dto);
        return Response.ok(new MensagemResponseDTO("Senha redefinida com sucesso.")).build();
    }

    private NewCookie montarCookieSessao(String valor, int maxAge) {
        NewCookie.SameSite sameSite = "Strict".equalsIgnoreCase(cookieSameSite)
            ? NewCookie.SameSite.STRICT
            : NewCookie.SameSite.LAX;
        return new NewCookie.Builder(cookieName)
            .value(valor)
            .path(cookiePath)
            .maxAge(maxAge)
            .httpOnly(true)
            .secure(cookieSecure)
            .sameSite(sameSite)
            .build();
    }

    private NewCookie montarCookieGoogleState(String valor, int maxAge) {
        return new NewCookie.Builder(GOOGLE_STATE_COOKIE)
            .value(valor)
            .path("/api/auth/google")
            .maxAge(maxAge)
            .httpOnly(true)
            .secure(cookieSecure)
            .sameSite(NewCookie.SameSite.LAX)
            .build();
    }

    private boolean prefereJson(HttpHeaders headers) {
        if (headers == null) {
            return false;
        }
        String accept = headers.getHeaderString(HttpHeaders.ACCEPT);
        if (accept == null || accept.isBlank()) {
            return false;
        }
        String lower = accept.toLowerCase();
        return (lower.contains("application/json") || lower.contains("application/problem+json"))
            && !lower.contains("text/html");
    }

    private String urlFrontend(String path) {
        String base = frontendUrl != null && frontendUrl.endsWith("/")
            ? frontendUrl.substring(0, frontendUrl.length() - 1)
            : (frontendUrl != null ? frontendUrl : "http://localhost:4200");
        return base + path;
    }
}
