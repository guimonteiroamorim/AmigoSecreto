package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.AtualizarTelefoneRequestDTO;
import br.unitins.amigosecreto.dto.AuthConfigResponseDTO;
import br.unitins.amigosecreto.dto.EsqueciSenhaRequestDTO;
import br.unitins.amigosecreto.dto.LoginRequestDTO;
import br.unitins.amigosecreto.dto.RedefinirSenhaRequestDTO;
import br.unitins.amigosecreto.dto.RegisterRequestDTO;
import br.unitins.amigosecreto.dto.UsuarioMeResponseDTO;
import br.unitins.amigosecreto.model.TipoTutorial;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.security.BffSession;

public interface AuthService {

    record ResultadoLogin(BffSession session, UsuarioMeResponseDTO usuario) {}

    record InicioGoogleOAuth(String authorizationUrl, String stateCookieHash) {}

    AuthConfigResponseDTO obterConfiguracaoPublica();

    InicioGoogleOAuth iniciarLoginGoogle();

    ResultadoLogin autenticarComGoogle(String code, String state, String stateCookieHash);

    UsuarioMeResponseDTO registrar(RegisterRequestDTO dto);

    ResultadoLogin autenticar(LoginRequestDTO dto);

    void logout(String sessionId);

    UsuarioMeResponseDTO buscarPerfilAtual(Usuario usuario);

    UsuarioMeResponseDTO atualizarMeuTelefone(Usuario usuario, AtualizarTelefoneRequestDTO dto);

    UsuarioMeResponseDTO concluirTutorial(Usuario usuario, TipoTutorial tipo);

    UsuarioMeResponseDTO resetarTutorial(Usuario usuario, TipoTutorial tipo);

    void solicitarRedefinicaoSenha(EsqueciSenhaRequestDTO dto);

    void redefinirSenha(RedefinirSenhaRequestDTO dto);
}
