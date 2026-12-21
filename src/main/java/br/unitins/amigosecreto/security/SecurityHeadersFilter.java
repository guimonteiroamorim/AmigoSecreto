package br.unitins.amigosecreto.security;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

@ApplicationScoped
public class SecurityHeadersFilter {

    @ServerResponseFilter
    public void addSecurityHeaders(ContainerRequestContext requestContext, ContainerResponseContext responseContext) {
        responseContext.getHeaders().putSingle("X-Content-Type-Options", "nosniff");
        String path = requestContext.getUriInfo() != null ? requestContext.getUriInfo().getPath() : "";
        if (path.startsWith("/api/auth") || path.contains("/sorteio")) {
            responseContext.getHeaders().putSingle("Cache-Control", "no-store");
            responseContext.getHeaders().putSingle("Pragma", "no-cache");
        }
    }
}
