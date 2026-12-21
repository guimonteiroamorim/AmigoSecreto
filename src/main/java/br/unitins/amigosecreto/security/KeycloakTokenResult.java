package br.unitins.amigosecreto.security;

import java.time.Instant;

public record KeycloakTokenResult(
    String accessToken,
    String refreshToken,
    Instant accessTokenExpiresAt,
    KeycloakClaims claims
) {}
