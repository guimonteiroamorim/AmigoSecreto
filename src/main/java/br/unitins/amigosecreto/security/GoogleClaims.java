package br.unitins.amigosecreto.security;

public record GoogleClaims(
    String sub,
    String email,
    String nomeCompleto,
    boolean emailVerified
) {}
