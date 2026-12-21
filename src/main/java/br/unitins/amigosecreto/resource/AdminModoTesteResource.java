package br.unitins.amigosecreto.resource;

import br.unitins.amigosecreto.dto.SalaResponseDTO;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.security.UsuarioAutenticadoService;
import br.unitins.amigosecreto.service.ModoTesteService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Modo de Teste exclusivo do Admin do Sistema (ADMIN global).
 * Organizadores comuns (ADMIN_SALA) recebem 403.
 */
@Path("/api/admin/modo-teste")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.WILDCARD)
@RolesAllowed("ADMIN")
public class AdminModoTesteResource {

    @Inject
    ModoTesteService modoTesteService;

    @Inject
    UsuarioAutenticadoService usuarioAutenticadoService;

    @GET
    @Path("/ativa")
    public Response buscarAtiva() {
        Usuario admin = usuarioAutenticadoService.exigirUsuarioAtivo();
        return modoTesteService.buscarAtivaDoAdmin(admin)
            .map(dto -> Response.ok(dto).build())
            .orElseGet(() -> Response.noContent().build());
    }

    @POST
    @Path("/iniciar")
    public Response iniciar() {
        Usuario admin = usuarioAutenticadoService.exigirUsuarioAtivo();
        SalaResponseDTO sala = modoTesteService.iniciarModoTeste(admin);
        return Response.status(Response.Status.CREATED).entity(sala).build();
    }

    @POST
    @Path("/{salaId}/sair")
    public Response sairPost(@PathParam("salaId") Long salaId) {
        Usuario admin = usuarioAutenticadoService.exigirUsuarioAtivo();
        modoTesteService.sairDoModoTeste(salaId, admin);
        return Response.noContent().build();
    }

    @DELETE
    @Path("/{salaId}")
    public Response sairDelete(@PathParam("salaId") Long salaId) {
        Usuario admin = usuarioAutenticadoService.exigirUsuarioAtivo();
        modoTesteService.sairDoModoTeste(salaId, admin);
        return Response.noContent().build();
    }
}
