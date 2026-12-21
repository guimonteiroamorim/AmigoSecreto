package br.unitins.amigosecreto.security;

import br.unitins.amigosecreto.exception.Problem;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Cookie;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;

/**
 * Protecao anti-CSRF para requisicoes autenticadas via cookie BFF.
 * Exige cabecalho customizado X-Requested-With: XMLHttpRequest e valida Origin/Referer
 * contra a allowlist configurada em app.security.cors-origins.
 */
@ApplicationScoped
public class CsrfProtectionFilter {

    private static final Set<String> METODOS_MUTACAO = Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final String HEADER_X_REQUESTED_WITH = "X-Requested-With";
    private static final String VALOR_ESPERADO_XRW = "XMLHttpRequest";
    private static final String PROBLEM_JSON = "application/problem+json";

    @ConfigProperty(name = "app.security.cookie.name", defaultValue = "as_session")
    String cookieName;

    @ConfigProperty(name = "app.security.cors-origins", defaultValue = "http://localhost:4200")
    String allowedOriginsRaw;

    @ServerRequestFilter(priority = Priorities.AUTHENTICATION + 10)
    public Response filter(ContainerRequestContext requestContext) {
        String method = requestContext.getMethod();
        if (method == null || !METODOS_MUTACAO.contains(method.toUpperCase(Locale.ROOT))) {
            return null;
        }

        Cookie sessionCookie = requestContext.getCookies().get(cookieName);
        if (sessionCookie == null || sessionCookie.getValue() == null || sessionCookie.getValue().isBlank()) {
            return null;
        }

        String xrw = requestContext.getHeaderString(HEADER_X_REQUESTED_WITH);
        if (xrw == null || !VALOR_ESPERADO_XRW.equalsIgnoreCase(xrw.trim())) {
            return forbiddenCsrf(requestContext, "Cabecalho anti-CSRF (X-Requested-With) ausente ou invalido.");
        }

        Set<String> allowedOrigins = parseAllowedOrigins();
        if (!allowedOrigins.isEmpty()) {
            String origin = requestContext.getHeaderString("Origin");
            String referer = requestContext.getHeaderString("Referer");
            if (origin != null && !origin.isBlank() && !origemPermitida(origin, allowedOrigins)) {
                return forbiddenCsrf(requestContext, "Origem da requisicao nao autorizada.");
            }
            if ((origin == null || origin.isBlank()) && referer != null && !referer.isBlank()
                && !origemPermitida(referer, allowedOrigins)) {
                return forbiddenCsrf(requestContext, "Referer da requisicao nao autorizado.");
            }
        }
        return null;
    }

    private Set<String> parseAllowedOrigins() {
        if (allowedOriginsRaw == null || allowedOriginsRaw.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(allowedOriginsRaw.split(","))
            .map(String::trim)
            .filter(s -> !s.isBlank() && !"*".equals(s))
            .map(this::normalizarOrigem)
            .filter(s -> s != null && !s.isBlank())
            .collect(Collectors.toSet());
    }

    private boolean origemPermitida(String headerValue, Set<String> allowed) {
        String normalizada = normalizarOrigem(headerValue);
        return normalizada != null && allowed.contains(normalizada);
    }

    private String normalizarOrigem(String url) {
        try {
            URI uri = URI.create(url.trim());
            if (uri.getScheme() == null || uri.getHost() == null) {
                return null;
            }
            String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            int port = uri.getPort();
            boolean defaultPort = (port == -1)
                || ("http".equals(scheme) && port == 80)
                || ("https".equals(scheme) && port == 443);
            return defaultPort ? (scheme + "://" + host) : (scheme + "://" + host + ":" + port);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private Response forbiddenCsrf(ContainerRequestContext requestContext, String detail) {
        String path = requestContext.getUriInfo() != null ? requestContext.getUriInfo().getPath() : "";
        Problem problem = Problem.of(
            "urn:amigo-secreto:erro:csrf",
            "Protecao CSRF",
            403,
            detail,
            path
        );
        return Response.status(403).type(PROBLEM_JSON).entity(problem).build();
    }
}
