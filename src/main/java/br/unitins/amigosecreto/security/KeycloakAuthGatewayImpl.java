package br.unitins.amigosecreto.security;

import br.unitins.amigosecreto.client.KeycloakRestClient;
import br.unitins.amigosecreto.client.KeycloakRoleRepresentation;
import br.unitins.amigosecreto.client.KeycloakTokenResponse;
import br.unitins.amigosecreto.exception.ConflictException;
import br.unitins.amigosecreto.exception.KeycloakIntegrationException;
import br.unitins.amigosecreto.exception.UnauthorizedOperationException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Integracao headless servidor-a-servidor com o Keycloak.
 * Nunca loga senhas, tokens, client_secret nem expoe URLs do Keycloak ao cliente final.
 */
@ApplicationScoped
public class KeycloakAuthGatewayImpl implements KeycloakAuthGateway {

    private static final Logger LOG = Logger.getLogger(KeycloakAuthGatewayImpl.class);

    @Inject
    @RestClient
    KeycloakRestClient keycloakRestClient;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "app.keycloak.realm")
    String realm;

    @ConfigProperty(name = "app.keycloak.client-id")
    String clientId;

    @ConfigProperty(name = "app.keycloak.client-secret")
    String clientSecret;

    @Override
    public KeycloakTokenResult loginComSenha(String email, String senha) {
        try {
            KeycloakTokenResponse resp = keycloakRestClient.tokenComSenha(
                realm,
                "password",
                clientId,
                clientSecret,
                email.trim().toLowerCase(Locale.ROOT),
                senha
            );
            return toResult(resp);
        } catch (WebApplicationException ex) {
            int status = ex.getResponse() != null ? ex.getResponse().getStatus() : 500;
            String detalhe = extrairErroSeguro(ex.getResponse());
            if (status == 400 || status == 401) {
                LOG.warnf("Keycloak loginComSenha rejeitado (HTTP %d, causa=%s).", status, detalhe);
                throw new UnauthorizedOperationException("E-mail ou senha invalidos.");
            }
            LOG.errorf("Keycloak loginComSenha falhou (HTTP %d, causa=%s).", status, detalhe);
            throw new KeycloakIntegrationException("Erro ao autenticar no provedor de identidade.", ex);
        } catch (Exception ex) {
            LOG.errorf("Falha de comunicacao em loginComSenha com o Keycloak (%s: %s).",
                ex.getClass().getSimpleName(), sanitizarMensagemExcecao(ex));
            throw new KeycloakIntegrationException("Falha de comunicacao com o provedor de identidade.", ex);
        }
    }

    @Override
    public KeycloakTokenResult renovarToken(String refreshToken) {
        try {
            KeycloakTokenResponse resp = keycloakRestClient.tokenComRefresh(
                realm,
                "refresh_token",
                clientId,
                clientSecret,
                refreshToken
            );
            return toResult(resp);
        } catch (WebApplicationException ex) {
            int status = ex.getResponse() != null ? ex.getResponse().getStatus() : 500;
            String detalhe = extrairErroSeguro(ex.getResponse());
            if (status == 400 || status == 401) {
                LOG.warnf("Keycloak renovarToken rejeitado (HTTP %d, causa=%s).", status, detalhe);
                throw new UnauthorizedOperationException("Sessao expirada. Faca login novamente.");
            }
            LOG.errorf("Keycloak renovarToken falhou (HTTP %d, causa=%s).", status, detalhe);
            throw new KeycloakIntegrationException("Erro ao renovar sessao no provedor de identidade.", ex);
        } catch (Exception ex) {
            LOG.errorf("Falha de comunicacao em renovarToken com o Keycloak (%s: %s).",
                ex.getClass().getSimpleName(), sanitizarMensagemExcecao(ex));
            throw new KeycloakIntegrationException("Falha ao renovar sessao.", ex);
        }
    }

    @Override
    public void encerrarSessao(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        try (Response ignored = keycloakRestClient.logout(realm, clientId, clientSecret, refreshToken)) {
            // Best-effort backchannel revoke
        } catch (Exception ex) {
            LOG.warnf("Falha nao bloqueante ao revogar sessao backchannel no Keycloak (%s).",
                ex.getClass().getSimpleName());
        }
    }

    @Override
    public String criarUsuarioParticipante(String nomeCompleto, String email, String senha) {
        String adminBearer = obterBearerServiceAccount();
        String emailNormalizado = email.trim().toLowerCase(Locale.ROOT);
        String[] partesNome = separarNome(nomeCompleto);

        Map<String, Object> credencial = Map.of(
            "type", "password",
            "value", senha,
            "temporary", false
        );

        Map<String, Object> payload = new HashMap<>();
        payload.put("username", emailNormalizado);
        payload.put("email", emailNormalizado);
        payload.put("firstName", partesNome[0]);
        payload.put("lastName", partesNome[1]);
        payload.put("enabled", true);
        payload.put("emailVerified", true);
        payload.put("requiredActions", List.of());
        payload.put("credentials", List.of(credencial));

        String keycloakId;
        try (Response resp = keycloakRestClient.criarUsuario(realm, adminBearer, payload)) {
            int status = resp.getStatus();
            if (status == 409) {
                throw new ConflictException("Ja existe uma conta cadastrada com este e-mail.");
            }
            if (status != 201) {
                String detalhe = extrairErroSeguro(resp);
                LOG.errorf("Keycloak criarUsuario falhou (HTTP %d, causa=%s). Verifique se o client possui scope kc-admin-api e permissoes realm-management.",
                    status, detalhe);
                throw new KeycloakIntegrationException("Nao foi possivel criar conta no provedor de identidade (HTTP " + status + ").");
            }
            URI location = resp.getLocation();
            if (location == null || location.getPath() == null) {
                LOG.error("Keycloak criarUsuario retornou HTTP 201 sem cabecalho Location.");
                throw new KeycloakIntegrationException("Resposta de criacao de usuario sem cabecalho Location.");
            }
            String path = location.getPath();
            keycloakId = path.substring(path.lastIndexOf('/') + 1);
        } catch (ConflictException | KeycloakIntegrationException ex) {
            throw ex;
        } catch (WebApplicationException ex) {
            int status = ex.getResponse() != null ? ex.getResponse().getStatus() : 500;
            if (status == 409) {
                throw new ConflictException("Ja existe uma conta cadastrada com este e-mail.");
            }
            LOG.errorf("Keycloak criarUsuario lancou WebApplicationException (HTTP %d, causa=%s).",
                status, extrairErroSeguro(ex.getResponse()));
            throw new KeycloakIntegrationException("Erro ao criar usuario no provedor de identidade.", ex);
        } catch (Exception ex) {
            LOG.errorf("Erro inesperado em criarUsuario no Keycloak (%s: %s).",
                ex.getClass().getSimpleName(), sanitizarMensagemExcecao(ex));
            throw new KeycloakIntegrationException("Erro inesperado ao criar usuario no provedor de identidade.", ex);
        }

        // Atribuir role PARTICIPANTE; se falhar, compensar excluindo o usuario recem-criado
        try {
            KeycloakRoleRepresentation role = keycloakRestClient.buscarRoleRealm(realm, "PARTICIPANTE", adminBearer);
            try (Response roleResp = keycloakRestClient.atribuirRolesRealm(realm, keycloakId, adminBearer, List.of(role))) {
                if (roleResp.getStatus() >= 300) {
                    LOG.errorf("Keycloak atribuirRolesRealm PARTICIPANTE falhou (HTTP %d, causa=%s).",
                        roleResp.getStatus(), extrairErroSeguro(roleResp));
                    throw new KeycloakIntegrationException("Falha ao atribuir papel PARTICIPANTE ao usuario.");
                }
            }
            return keycloakId;
        } catch (Exception ex) {
            if (ex instanceof WebApplicationException wae) {
                int status = wae.getResponse() != null ? wae.getResponse().getStatus() : 500;
                LOG.errorf("Keycloak buscar/atribuir role PARTICIPANTE falhou (HTTP %d, causa=%s).",
                    status, extrairErroSeguro(wae.getResponse()));
            }
            excluirUsuario(keycloakId);
            if (ex instanceof KeycloakIntegrationException kie) {
                throw kie;
            }
            throw new KeycloakIntegrationException("Falha ao finalizar configuracao de papel do usuario.", ex);
        }
    }

    @Override
    public void excluirUsuario(String keycloakId) {
        if (keycloakId == null || keycloakId.isBlank()) {
            return;
        }
        try {
            String adminBearer = obterBearerServiceAccount();
            try (Response ignored = keycloakRestClient.excluirUsuario(realm, keycloakId, adminBearer)) {
                // Compensacao concluida
            }
        } catch (Exception ex) {
            LOG.errorf("Falha ao executar exclusao compensatoria de usuario no Keycloak (%s).",
                ex.getClass().getSimpleName());
        }
    }

    @Override
    public void redefinirSenha(String keycloakId, String novaSenha) {
        try {
            String adminBearer = obterBearerServiceAccount();
            Map<String, Object> credencial = Map.of(
                "type", "password",
                "value", novaSenha,
                "temporary", false
            );
            try (Response resp = keycloakRestClient.redefinirSenha(realm, keycloakId, adminBearer, credencial)) {
                if (resp.getStatus() >= 300) {
                    LOG.errorf("Keycloak redefinirSenha falhou (HTTP %d, causa=%s).",
                        resp.getStatus(), extrairErroSeguro(resp));
                    throw new KeycloakIntegrationException("Nao foi possivel atualizar a senha no provedor de identidade.");
                }
            }
            try (Response ignored = keycloakRestClient.encerrarTodasSessoesUsuario(realm, keycloakId, adminBearer)) {
                // Sessoes encerradas
            } catch (Exception ignored) {
                LOG.warn("Falha nao bloqueante ao encerrar sessoes SSO apos redefinicao de senha.");
            }
        } catch (KeycloakIntegrationException ex) {
            throw ex;
        } catch (WebApplicationException ex) {
            int status = ex.getResponse() != null ? ex.getResponse().getStatus() : 500;
            LOG.errorf("Keycloak redefinirSenha lancou HTTP %d (causa=%s).", status, extrairErroSeguro(ex.getResponse()));
            throw new KeycloakIntegrationException("Erro ao redefinir senha no provedor de identidade.", ex);
        } catch (Exception ex) {
            LOG.errorf("Erro em redefinirSenha no Keycloak (%s: %s).",
                ex.getClass().getSimpleName(), sanitizarMensagemExcecao(ex));
            throw new KeycloakIntegrationException("Erro ao redefinir senha no provedor de identidade.", ex);
        }
    }

    @Override
    public void alterarStatusUsuario(String keycloakId, boolean enabled) {
        try {
            String adminBearer = obterBearerServiceAccount();
            try (Response resp = keycloakRestClient.atualizarUsuario(realm, keycloakId, adminBearer, Map.of("enabled", enabled))) {
                if (resp.getStatus() >= 300) {
                    LOG.errorf("Keycloak alterarStatusUsuario falhou (HTTP %d, causa=%s).",
                        resp.getStatus(), extrairErroSeguro(resp));
                    throw new KeycloakIntegrationException("Nao foi possivel alterar status do usuario no provedor de identidade.");
                }
            }
            if (!enabled) {
                try (Response ignored = keycloakRestClient.encerrarTodasSessoesUsuario(realm, keycloakId, adminBearer)) {
                    // Sessoes encerradas
                } catch (Exception ignored) {
                    LOG.warn("Falha nao bloqueante ao encerrar sessoes SSO apos desativacao.");
                }
            }
        } catch (KeycloakIntegrationException ex) {
            throw ex;
        } catch (WebApplicationException ex) {
            int status = ex.getResponse() != null ? ex.getResponse().getStatus() : 500;
            LOG.errorf("Keycloak alterarStatusUsuario lancou HTTP %d (causa=%s).", status, extrairErroSeguro(ex.getResponse()));
            throw new KeycloakIntegrationException("Erro ao alterar status no provedor de identidade.", ex);
        } catch (Exception ex) {
            LOG.errorf("Erro em alterarStatusUsuario no Keycloak (%s: %s).",
                ex.getClass().getSimpleName(), sanitizarMensagemExcecao(ex));
            throw new KeycloakIntegrationException("Erro ao alterar status no provedor de identidade.", ex);
        }
    }

    /**
     * Atribui a realm role ADMIN no Keycloak mantendo PARTICIPANTE (pois todo ADMIN tambem pode participar
     * das salas e nunca ficara sem role base em eventual revogacao futura).
     */
    @Override
    public void promoverParaAdmin(String keycloakId) {
        try {
            String adminBearer = obterBearerServiceAccount();
            KeycloakRoleRepresentation roleAdmin = keycloakRestClient.buscarRoleRealm(realm, "ADMIN", adminBearer);
            try (Response resp = keycloakRestClient.atribuirRolesRealm(realm, keycloakId, adminBearer, List.of(roleAdmin))) {
                if (resp.getStatus() >= 300) {
                    LOG.errorf("Keycloak promoverParaAdmin falhou (HTTP %d, causa=%s).",
                        resp.getStatus(), extrairErroSeguro(resp));
                    throw new KeycloakIntegrationException("Nao foi possivel atribuir papel ADMIN no provedor de identidade.");
                }
            }
            try (Response ignored = keycloakRestClient.encerrarTodasSessoesUsuario(realm, keycloakId, adminBearer)) {
                // Forca emissao de novos tokens com a role ADMIN no proximo login
            } catch (Exception ignored) {
                LOG.warn("Falha nao bloqueante ao encerrar sessoes SSO apos promocao a ADMIN.");
            }
        } catch (KeycloakIntegrationException ex) {
            throw ex;
        } catch (WebApplicationException ex) {
            int status = ex.getResponse() != null ? ex.getResponse().getStatus() : 500;
            LOG.errorf("Keycloak promoverParaAdmin lancou HTTP %d (causa=%s).", status, extrairErroSeguro(ex.getResponse()));
            throw new KeycloakIntegrationException("Erro ao promover usuario a ADMIN no provedor de identidade.", ex);
        } catch (Exception ex) {
            LOG.errorf("Erro em promoverParaAdmin no Keycloak (%s: %s).",
                ex.getClass().getSimpleName(), sanitizarMensagemExcecao(ex));
            throw new KeycloakIntegrationException("Erro ao promover usuario a ADMIN no provedor de identidade.", ex);
        }
    }

    /**
     * Garante a realm role PARTICIPANTE e remove a role ADMIN no Keycloak, encerrando sessoes SSO ativas
     * para revogacao imediata de privilegios.
     */
    @Override
    public void revogarAdmin(String keycloakId) {
        try {
            String adminBearer = obterBearerServiceAccount();
            KeycloakRoleRepresentation roleParticipante = keycloakRestClient.buscarRoleRealm(realm, "PARTICIPANTE", adminBearer);
            try (Response addResp = keycloakRestClient.atribuirRolesRealm(realm, keycloakId, adminBearer, List.of(roleParticipante))) {
                if (addResp.getStatus() >= 300) {
                    LOG.errorf("Keycloak revogarAdmin (garantir PARTICIPANTE) falhou (HTTP %d, causa=%s).",
                        addResp.getStatus(), extrairErroSeguro(addResp));
                    throw new KeycloakIntegrationException("Nao foi possivel garantir papel PARTICIPANTE no provedor de identidade.");
                }
            }
            KeycloakRoleRepresentation roleAdmin = keycloakRestClient.buscarRoleRealm(realm, "ADMIN", adminBearer);
            try (Response delResp = keycloakRestClient.removerRolesRealm(realm, keycloakId, adminBearer, List.of(roleAdmin))) {
                if (delResp.getStatus() >= 300 && delResp.getStatus() != 404) {
                    LOG.errorf("Keycloak revogarAdmin (remover ADMIN) falhou (HTTP %d, causa=%s).",
                        delResp.getStatus(), extrairErroSeguro(delResp));
                    throw new KeycloakIntegrationException("Nao foi possivel remover papel ADMIN no provedor de identidade.");
                }
            }
            try (Response ignored = keycloakRestClient.encerrarTodasSessoesUsuario(realm, keycloakId, adminBearer)) {
                // Revogacao imediata no SSO do Keycloak
            } catch (Exception ignored) {
                LOG.warn("Falha nao bloqueante ao encerrar sessoes SSO apos revogacao de ADMIN.");
            }
        } catch (KeycloakIntegrationException ex) {
            throw ex;
        } catch (WebApplicationException ex) {
            int status = ex.getResponse() != null ? ex.getResponse().getStatus() : 500;
            LOG.errorf("Keycloak revogarAdmin lancou HTTP %d (causa=%s).", status, extrairErroSeguro(ex.getResponse()));
            throw new KeycloakIntegrationException("Erro ao revogar papel ADMIN no provedor de identidade.", ex);
        } catch (Exception ex) {
            LOG.errorf("Erro em revogarAdmin no Keycloak (%s: %s).",
                ex.getClass().getSimpleName(), sanitizarMensagemExcecao(ex));
            throw new KeycloakIntegrationException("Erro ao revogar papel ADMIN no provedor de identidade.", ex);
        }
    }

    @Override
    public void validarSenhaAtual(String email, String senha) {
        KeycloakTokenResult resultado = loginComSenha(email, senha);
        // Revoga imediatamente a sessao temporaria sem afetar a sessao BFF do usuario
        encerrarSessao(resultado.refreshToken());
    }

    @Override
    public void atualizarDadosUsuario(String keycloakId, String nomeCompleto, String email) {
        try {
            String adminBearer = obterBearerServiceAccount();
            String emailNormalizado = email.trim().toLowerCase(Locale.ROOT);
            String[] partes = separarNome(nomeCompleto);

            Map<String, Object> payload = new HashMap<>();
            payload.put("username", emailNormalizado);
            payload.put("email", emailNormalizado);
            payload.put("firstName", partes[0]);
            payload.put("lastName", partes[1]);
            payload.put("emailVerified", true);

            try (Response resp = keycloakRestClient.atualizarUsuario(realm, keycloakId, adminBearer, payload)) {
                if (resp.getStatus() == 409) {
                    throw new ConflictException("Ja existe outra conta com este e-mail.");
                }
                if (resp.getStatus() >= 300) {
                    LOG.errorf("Keycloak atualizarDadosUsuario falhou (HTTP %d, causa=%s).",
                        resp.getStatus(), extrairErroSeguro(resp));
                    throw new KeycloakIntegrationException("Nao foi possivel atualizar dados do usuario no provedor de identidade.");
                }
            }
        } catch (ConflictException | KeycloakIntegrationException ex) {
            throw ex;
        } catch (WebApplicationException ex) {
            int status = ex.getResponse() != null ? ex.getResponse().getStatus() : 500;
            if (status == 409) {
                throw new ConflictException("Ja existe outra conta com este e-mail.");
            }
            LOG.errorf("Keycloak atualizarDadosUsuario lancou HTTP %d (causa=%s).", status, extrairErroSeguro(ex.getResponse()));
            throw new KeycloakIntegrationException("Erro ao atualizar dados do usuario no provedor de identidade.", ex);
        } catch (Exception ex) {
            LOG.errorf("Erro em atualizarDadosUsuario no Keycloak (%s: %s).",
                ex.getClass().getSimpleName(), sanitizarMensagemExcecao(ex));
            throw new KeycloakIntegrationException("Erro ao atualizar dados do usuario no provedor de identidade.", ex);
        }
    }

    private String obterBearerServiceAccount() {
        try {
            KeycloakTokenResponse resp = keycloakRestClient.tokenServiceAccount(
                realm,
                "client_credentials",
                clientId,
                clientSecret
            );
            if (resp == null || resp.accessToken() == null || resp.accessToken().isBlank()) {
                LOG.error("Keycloak service account retornou resposta sem access_token.");
                throw new KeycloakIntegrationException("Service account nao retornou token valido.");
            }
            return "Bearer " + resp.accessToken();
        } catch (KeycloakIntegrationException ex) {
            throw ex;
        } catch (WebApplicationException ex) {
            int status = ex.getResponse() != null ? ex.getResponse().getStatus() : 500;
            LOG.errorf("Falha ao autenticar service account no Keycloak (HTTP %d, causa=%s, clientId=%s).",
                status, extrairErroSeguro(ex.getResponse()), clientId);
            throw new KeycloakIntegrationException("Falha ao autenticar service account no Keycloak.", ex);
        } catch (Exception ex) {
            LOG.errorf("Falha de comunicacao ao autenticar service account no Keycloak (%s: %s).",
                ex.getClass().getSimpleName(), sanitizarMensagemExcecao(ex));
            throw new KeycloakIntegrationException("Falha ao autenticar service account no Keycloak.", ex);
        }
    }

    private KeycloakTokenResult toResult(KeycloakTokenResponse resp) {
        if (resp == null || resp.accessToken() == null || resp.accessToken().isBlank()) {
            throw new KeycloakIntegrationException("Resposta de token invalida do Keycloak.");
        }
        KeycloakClaims claims = extrairClaims(resp.accessToken());
        Instant expiresAt = Instant.now().plusSeconds(Math.max(30L, resp.expiresIn()));
        return new KeycloakTokenResult(resp.accessToken(), resp.refreshToken(), expiresAt, claims);
    }

    KeycloakClaims extrairClaims(String accessToken) {
        try {
            String[] parts = accessToken.split("\\.");
            if (parts.length < 2) {
                throw new KeycloakIntegrationException("Token retornado em formato invalido.");
            }
            byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
            JsonNode root = objectMapper.readTree(new String(decoded, StandardCharsets.UTF_8));
            String sub = root.path("sub").asString("");
            String email = root.path("email").asString(root.path("preferred_username").asString(""));
            String name = root.path("name").asString(email);

            Set<String> roles = new HashSet<>();
            JsonNode rolesNode = root.path("realm_access").path("roles");
            if (rolesNode.isArray()) {
                for (JsonNode r : rolesNode) {
                    String roleName = r.asString("");
                    if ("ADMIN".equals(roleName) || "PARTICIPANTE".equals(roleName)) {
                        roles.add(roleName);
                    }
                }
            }
            if (roles.isEmpty()) {
                roles.add("PARTICIPANTE");
            }
            if (sub.isBlank()) {
                throw new KeycloakIntegrationException("Token sem identificador de sujeito (sub).");
            }
            return new KeycloakClaims(sub, email.toLowerCase(Locale.ROOT), name, Set.copyOf(roles));
        } catch (KeycloakIntegrationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new KeycloakIntegrationException("Falha ao interpretar claims do token.", ex);
        }
    }

    private String[] separarNome(String nomeCompleto) {
        String limpo = nomeCompleto.trim().replaceAll("\\s+", " ");
        int idx = limpo.indexOf(' ');
        if (idx < 0) {
            return new String[] {limpo, "Familia"};
        }
        return new String[] {limpo.substring(0, idx), limpo.substring(idx + 1)};
    }

    /**
     * Extrai apenas codigos de erro seguros da resposta do Keycloak (sem tokens, senhas ou segredos).
     */
    private String extrairErroSeguro(Response response) {
        if (response == null) {
            return "sem_resposta";
        }
        try {
            String body = response.hasEntity() ? response.readEntity(String.class) : "";
            if (body == null || body.isBlank()) {
                return "corpo_vazio";
            }
            JsonNode node = objectMapper.readTree(body);
            String err = node.path("error").asString("");
            String desc = node.path("error_description").asString(node.path("errorMessage").asString(""));
            String combinado = (!err.isBlank() && !desc.isBlank())
                ? (err + " - " + desc)
                : (!err.isBlank() ? err : desc);
            if (!combinado.isBlank()) {
                return combinado.length() > 160 ? combinado.substring(0, 160) : combinado;
            }
            return "erro_http_" + response.getStatus();
        } catch (Exception ignored) {
            return "erro_http_" + response.getStatus();
        }
    }

    private String sanitizarMensagemExcecao(Exception ex) {
        String msg = ex.getMessage();
        if (msg == null || msg.isBlank()) {
            return "sem_detalhe";
        }
        return msg.length() > 160 ? msg.substring(0, 160) : msg;
    }
}
