package br.unitins.amigosecreto.security;

import java.time.Instant;
import java.util.Set;

public record BffSession(
    String sessionId,
    Long usuarioId,
    String keycloakId,
    String email,
    Set<String> roles,
    String accessToken,
    String refreshToken,
    Instant accessTokenExpiresAt,
    Instant createdAt,
    Instant lastAccessedAt
) {
    public boolean precisaRenovar(Instant agora) {
        return accessTokenExpiresAt != null && !agora.plusSeconds(30).isBefore(accessTokenExpiresAt);
    }

    public BffSession comAcessoAtualizado(Instant agora) {
        return new BffSession(
            sessionId,
            usuarioId,
            keycloakId,
            email,
            roles,
            accessToken,
            refreshToken,
            accessTokenExpiresAt,
            createdAt,
            agora
        );
    }

    public BffSession comTokensAtualizados(
        String novoAccessToken,
        String novoRefreshToken,
        Instant novoExpiresAt,
        Set<String> novasRoles,
        Instant agora
    ) {
        return new BffSession(
            sessionId,
            usuarioId,
            keycloakId,
            email,
            novasRoles == null || novasRoles.isEmpty() ? roles : Set.copyOf(novasRoles),
            novoAccessToken,
            novoRefreshToken != null && !novoRefreshToken.isBlank() ? novoRefreshToken : refreshToken,
            novoExpiresAt,
            createdAt,
            agora
        );
    }
}
