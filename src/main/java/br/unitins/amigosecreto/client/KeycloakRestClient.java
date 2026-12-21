package br.unitins.amigosecreto.client;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.FormParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.Map;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * Cliente REST interno (servidor-a-servidor) para o Keycloak na rede privada app_net.
 * Nunca e exposto ao navegador do usuario final.
 */
@RegisterRestClient(configKey = "keycloak-api")
public interface KeycloakRestClient {

    @POST
    @Path("/realms/{realm}/protocol/openid-connect/token")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    @Produces(MediaType.APPLICATION_JSON)
    KeycloakTokenResponse tokenComSenha(
        @PathParam("realm") String realm,
        @FormParam("grant_type") String grantType,
        @FormParam("client_id") String clientId,
        @FormParam("client_secret") String clientSecret,
        @FormParam("username") String username,
        @FormParam("password") String password
    );

    @POST
    @Path("/realms/{realm}/protocol/openid-connect/token")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    @Produces(MediaType.APPLICATION_JSON)
    KeycloakTokenResponse tokenComRefresh(
        @PathParam("realm") String realm,
        @FormParam("grant_type") String grantType,
        @FormParam("client_id") String clientId,
        @FormParam("client_secret") String clientSecret,
        @FormParam("refresh_token") String refreshToken
    );

    @POST
    @Path("/realms/{realm}/protocol/openid-connect/token")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    @Produces(MediaType.APPLICATION_JSON)
    KeycloakTokenResponse tokenServiceAccount(
        @PathParam("realm") String realm,
        @FormParam("grant_type") String grantType,
        @FormParam("client_id") String clientId,
        @FormParam("client_secret") String clientSecret
    );

    @POST
    @Path("/realms/{realm}/protocol/openid-connect/logout")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    Response logout(
        @PathParam("realm") String realm,
        @FormParam("client_id") String clientId,
        @FormParam("client_secret") String clientSecret,
        @FormParam("refresh_token") String refreshToken
    );

    @POST
    @Path("/admin/realms/{realm}/users")
    @Consumes(MediaType.APPLICATION_JSON)
    Response criarUsuario(
        @PathParam("realm") String realm,
        @HeaderParam("Authorization") String bearerToken,
        Map<String, Object> payload
    );

    @DELETE
    @Path("/admin/realms/{realm}/users/{userId}")
    Response excluirUsuario(
        @PathParam("realm") String realm,
        @PathParam("userId") String userId,
        @HeaderParam("Authorization") String bearerToken
    );

    @PUT
    @Path("/admin/realms/{realm}/users/{userId}")
    @Consumes(MediaType.APPLICATION_JSON)
    Response atualizarUsuario(
        @PathParam("realm") String realm,
        @PathParam("userId") String userId,
        @HeaderParam("Authorization") String bearerToken,
        Map<String, Object> payload
    );

    @PUT
    @Path("/admin/realms/{realm}/users/{userId}/reset-password")
    @Consumes(MediaType.APPLICATION_JSON)
    Response redefinirSenha(
        @PathParam("realm") String realm,
        @PathParam("userId") String userId,
        @HeaderParam("Authorization") String bearerToken,
        Map<String, Object> credentialPayload
    );

    @POST
    @Path("/admin/realms/{realm}/users/{userId}/logout")
    Response encerrarTodasSessoesUsuario(
        @PathParam("realm") String realm,
        @PathParam("userId") String userId,
        @HeaderParam("Authorization") String bearerToken
    );

    @GET
    @Path("/admin/realms/{realm}/roles/{roleName}")
    @Produces(MediaType.APPLICATION_JSON)
    KeycloakRoleRepresentation buscarRoleRealm(
        @PathParam("realm") String realm,
        @PathParam("roleName") String roleName,
        @HeaderParam("Authorization") String bearerToken
    );

    @POST
    @Path("/admin/realms/{realm}/users/{userId}/role-mappings/realm")
    @Consumes(MediaType.APPLICATION_JSON)
    Response atribuirRolesRealm(
        @PathParam("realm") String realm,
        @PathParam("userId") String userId,
        @HeaderParam("Authorization") String bearerToken,
        List<KeycloakRoleRepresentation> roles
    );

    @DELETE
    @Path("/admin/realms/{realm}/users/{userId}/role-mappings/realm")
    @Consumes(MediaType.APPLICATION_JSON)
    Response removerRolesRealm(
        @PathParam("realm") String realm,
        @PathParam("userId") String userId,
        @HeaderParam("Authorization") String bearerToken,
        List<KeycloakRoleRepresentation> roles
    );
}
