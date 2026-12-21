package br.unitins.amigosecreto.security;

import java.time.Instant;
import java.util.Set;

public record KeycloakClaims(
    String subject,
    String email,
    String nomeCompleto,
    Set<String> roles
) {}
