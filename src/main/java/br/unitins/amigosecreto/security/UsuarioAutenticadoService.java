package br.unitins.amigosecreto.security;

import br.unitins.amigosecreto.exception.UnauthorizedOperationException;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.Optional;

@ApplicationScoped
public class UsuarioAutenticadoService {

    @Inject
    SecurityIdentity securityIdentity;

    @Inject
    UsuarioRepository usuarioRepository;

    public Usuario exigirUsuarioAtivo() {
        if (securityIdentity == null || securityIdentity.isAnonymous() || securityIdentity.getPrincipal() == null) {
            throw new UnauthorizedOperationException("Autenticacao obrigatoria.");
        }

        Object attrId = securityIdentity.getAttribute(BffCookieAuthenticationMechanism.ATTR_USUARIO_ID);
        Optional<Usuario> usuarioOpt = Optional.empty();
        if (attrId instanceof Long usuarioId) {
            usuarioOpt = usuarioRepository.findAtivoById(usuarioId);
        }

        if (usuarioOpt.isEmpty()) {
            String principalName = securityIdentity.getPrincipal().getName();
            usuarioOpt = usuarioRepository.findByKeycloakId(principalName)
                .or(() -> usuarioRepository.findByEmailIgnoreCase(principalName))
                .filter(Usuario::isAtivo);
        }

        return usuarioOpt.orElseThrow(() -> new UnauthorizedOperationException("Sessao invalida ou conta desativada."));
    }

    public boolean isAdmin() {
        if (securityIdentity == null || securityIdentity.isAnonymous()) {
            return false;
        }
        return securityIdentity.hasRole(PapelUsuario.ADMIN.name());
    }

    public Optional<String> getSessionIdAtual() {
        if (securityIdentity == null || securityIdentity.isAnonymous()) {
            return Optional.empty();
        }
        Object attr = securityIdentity.getAttribute(BffCookieAuthenticationMechanism.ATTR_SESSION_ID);
        return attr instanceof String s && !s.isBlank() ? Optional.of(s) : Optional.empty();
    }
}
