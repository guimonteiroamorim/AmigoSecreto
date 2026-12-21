package br.unitins.amigosecreto.security;

import io.quarkus.security.identity.IdentityProviderManager;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.request.AuthenticationRequest;
import io.quarkus.security.runtime.QuarkusPrincipal;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.quarkus.vertx.http.runtime.security.ChallengeData;
import io.quarkus.vertx.http.runtime.security.HttpAuthenticationMechanism;
import io.quarkus.vertx.http.runtime.security.HttpCredentialTransport;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import io.vertx.core.http.Cookie;
import io.vertx.ext.web.RoutingContext;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.time.Instant;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
@Priority(1)
public class BffCookieAuthenticationMechanism implements HttpAuthenticationMechanism {

    public static final String ATTR_SESSION_ID = "bff_session_id";
    public static final String ATTR_USUARIO_ID = "bff_usuario_id";
    public static final String ATTR_USUARIO_EMAIL = "bff_usuario_email";

    @Inject
    BffSessionStore sessionStore;

    @Inject
    KeycloakAuthGateway keycloakAuthGateway;

    @ConfigProperty(name = "app.security.cookie.name", defaultValue = "as_session")
    String cookieName;

    @Override
    public Uni<SecurityIdentity> authenticate(RoutingContext context, IdentityProviderManager identityProviderManager) {
        Cookie cookie = context.request().getCookie(cookieName);
        if (cookie == null || cookie.getValue() == null || cookie.getValue().isBlank()) {
            return Uni.createFrom().optional(Optional.empty());
        }

        String sessionId = cookie.getValue();
        Optional<BffSession> sessionOpt = sessionStore.buscarValida(sessionId);
        if (sessionOpt.isEmpty()) {
            return Uni.createFrom().optional(Optional.empty());
        }

        BffSession session = sessionOpt.get();
        Instant agora = Instant.now();
        if (!session.precisaRenovar(agora)) {
            return Uni.createFrom().item(criarIdentity(session));
        }

        if (session.refreshToken() == null || session.refreshToken().isBlank()) {
            sessionStore.invalidar(sessionId);
            return Uni.createFrom().optional(Optional.empty());
        }

        // Renovacao transparente via refresh_token em worker pool para nao bloquear event loop
        return Uni.createFrom().item(() -> renovarSessao(session))
            .runSubscriptionOn(Infrastructure.getDefaultWorkerPool());
    }

    private SecurityIdentity renovarSessao(BffSession session) {
        try {
            KeycloakTokenResult refreshed = keycloakAuthGateway.renovarToken(session.refreshToken());
            Optional<BffSession> updated = sessionStore.atualizarTokens(
                session.sessionId(),
                refreshed.accessToken(),
                refreshed.refreshToken(),
                refreshed.accessTokenExpiresAt(),
                refreshed.claims().roles()
            );
            return updated.map(this::criarIdentity).orElse(null);
        } catch (Exception ex) {
            sessionStore.invalidar(session.sessionId());
            return null;
        }
    }

    private SecurityIdentity criarIdentity(BffSession session) {
        QuarkusSecurityIdentity.Builder builder = QuarkusSecurityIdentity.builder()
            .setPrincipal(new QuarkusPrincipal(session.keycloakId()))
            .addAttribute(ATTR_SESSION_ID, session.sessionId())
            .addAttribute(ATTR_USUARIO_ID, session.usuarioId())
            .addAttribute(ATTR_USUARIO_EMAIL, session.email());
        for (String role : session.roles()) {
            builder.addRole(role);
        }
        return builder.build();
    }

    @Override
    public Uni<ChallengeData> getChallenge(RoutingContext context) {
        return Uni.createFrom().item(new ChallengeData(401, null, null));
    }

    @Override
    public Set<Class<? extends AuthenticationRequest>> getCredentialTypes() {
        return Collections.emptySet();
    }

    @Override
    public Uni<HttpCredentialTransport> getCredentialTransport(RoutingContext context) {
        return Uni.createFrom().item(new HttpCredentialTransport(HttpCredentialTransport.Type.COOKIE, cookieName));
    }
}
