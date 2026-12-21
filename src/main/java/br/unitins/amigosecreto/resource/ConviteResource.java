package br.unitins.amigosecreto.resource;

import br.unitins.amigosecreto.dto.ConviteResponseDTO;
import br.unitins.amigosecreto.dto.ConvitesLoteRequestDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.security.UsuarioAutenticadoService;
import br.unitins.amigosecreto.service.ConviteService;
import br.unitins.amigosecreto.service.SalaService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;

@Path("/api/salas/{salaId}/convites")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Authenticated
public class ConviteResource {

    @Inject
    ConviteService conviteService;

    @Inject
    SalaService salaService;

    @Inject
    UsuarioAutenticadoService usuarioAutenticadoService;

    @POST
    public Response adicionar(@PathParam("salaId") Long salaId, @Valid ConvitesLoteRequestDTO dto) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        List<ConviteResponseDTO> criados = conviteService.adicionarConvites(salaId, dto, usuario);
        return Response.status(Response.Status.CREATED).entity(criados).build();
    }

    @GET
    public PageResponse<ConviteResponseDTO> listar(
        @PathParam("salaId") Long salaId,
        @QueryParam("page") @DefaultValue("0") int page,
        @QueryParam("pageSize") @DefaultValue("20") int pageSize
    ) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        return conviteService.listar(salaId, page, pageSize);
    }

    @DELETE
    @Path("/{conviteId}")
    public Response desativar(@PathParam("salaId") Long salaId, @PathParam("conviteId") Long conviteId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        conviteService.desativar(salaId, conviteId, usuario);
        return Response.noContent().build();
    }
}
