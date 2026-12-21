package br.unitins.amigosecreto.resource;

import br.unitins.amigosecreto.dto.ParticipacaoResponseDTO;
import br.unitins.amigosecreto.dto.ResumoParticipacaoAdminResponseDTO;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.security.UsuarioAutenticadoService;
import br.unitins.amigosecreto.service.ParticipacaoService;
import br.unitins.amigosecreto.service.SalaService;
import io.quarkus.security.Authenticated;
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

@Path("/api/salas/{salaId}/participacao")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Authenticated
public class ParticipacaoResource {

    @Inject
    ParticipacaoService participacaoService;

    @Inject
    SalaService salaService;

    @Inject
    UsuarioAutenticadoService usuarioAutenticadoService;

    @POST
    @Path("/confirmar")
    public ParticipacaoResponseDTO confirmar(@PathParam("salaId") Long salaId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return participacaoService.confirmar(salaId, usuario);
    }

    @DELETE
    @Path("/confirmar")
    public ParticipacaoResponseDTO cancelarConfirmacao(@PathParam("salaId") Long salaId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return participacaoService.cancelarConfirmacao(salaId, usuario);
    }

    /**
     * Permite ao participante sair da sala antes do sorteio.
     */
    @DELETE
    @Path("/sair")
    public Response sairDaSala(@PathParam("salaId") Long salaId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        participacaoService.sairDaSala(salaId, usuario);
        return Response.noContent().build();
    }

    @GET
    @Path("/admin/resumo")
    public ResumoParticipacaoAdminResponseDTO obterResumoAdmin(@PathParam("salaId") Long salaId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        return participacaoService.obterResumoAdmin(salaId);
    }

    @DELETE
    @Path("/admin/{usuarioId}")
    public Response inativarParticipante(@PathParam("salaId") Long salaId, @PathParam("usuarioId") Long usuarioId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        participacaoService.inativarParticipante(salaId, usuarioId, usuario);
        return Response.noContent().build();
    }
}
