package br.unitins.amigosecreto.security;

public interface KeycloakAuthGateway {

    KeycloakTokenResult loginComSenha(String email, String senha);

    KeycloakTokenResult renovarToken(String refreshToken);

    void encerrarSessao(String refreshToken);

    String criarUsuarioParticipante(String nomeCompleto, String email, String senha);

    void excluirUsuario(String keycloakId);

    void redefinirSenha(String keycloakId, String novaSenha);

    void alterarStatusUsuario(String keycloakId, boolean enabled);

    void promoverParaAdmin(String keycloakId);

    void revogarAdmin(String keycloakId);

    void validarSenhaAtual(String email, String senha);

    void atualizarDadosUsuario(String keycloakId, String nomeCompleto, String email);
}
