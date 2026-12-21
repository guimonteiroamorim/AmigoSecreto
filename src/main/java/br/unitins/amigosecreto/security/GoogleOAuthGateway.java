package br.unitins.amigosecreto.security;

public interface GoogleOAuthGateway {

    boolean isConfigurado();

    String construirUrlAutorizacao(String state);

    GoogleClaims trocarCodigoEValidarIdToken(String code);
}
