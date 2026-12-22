package br.unitins.amigosecreto.resource;

import br.unitins.amigosecreto.dto.ExecutarSorteioRequestDTO;
import br.unitins.amigosecreto.dto.MeuSorteioResponseDTO;
import br.unitins.amigosecreto.dto.RefazerSorteioRequestDTO;
import br.unitins.amigosecreto.dto.SorteioAdminTodosResponseDTO;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.security.UsuarioAutenticadoService;
import br.unitins.amigosecreto.service.SalaService;
import br.unitins.amigosecreto.service.SorteioService;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.List;

@Path("/api/salas/{salaId}/sorteio")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Authenticated
public class SorteioResource {

    @Inject
    SorteioService sorteioService;

    @Inject
    SalaService salaService;

    @Inject
    UsuarioAutenticadoService usuarioAutenticadoService;

    /**
     * Participante consulta EXCLUSIVAMENTE quem ele mesmo tirou.
     * Proibido aceitar usuarioId por parametro (anti-IDOR).
     */
    @GET
    @Path("/meu")
    public MeuSorteioResponseDTO consultarMeu(@PathParam("salaId") Long salaId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return sorteioService.consultarMeuSorteio(salaId, usuario);
    }

    /**
     * Registra a primeira revelacao (idempotente) para controlar animacao de suspense na 1a vez.
     */
    @POST
    @Path("/meu/revelar")
    public MeuSorteioResponseDTO revelarMeu(@PathParam("salaId") Long salaId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return sorteioService.revelarMeuSorteio(salaId, usuario);
    }

    /**
     * Exclusivo do Admin do Sistema (ADMIN global) para suporte/testes.
     * Organizadores da sala (ADMIN_SALA) recebem 403 para preservar o sigilo da brincadeira.
     */
    @GET
    @Path("/admin/todos")
    @RolesAllowed("ADMIN")
    public SorteioAdminTodosResponseDTO consultarTodosAdmin(
        @PathParam("salaId") Long salaId,
        @QueryParam("rodada") Integer rodada
    ) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return sorteioService.consultarTodosAdmin(salaId, rodada, usuario);
    }

    @POST
    @Path("/admin/executar")
    public SorteioAdminTodosResponseDTO executarManual(
        @PathParam("salaId") Long salaId,
        @Valid ExecutarSorteioRequestDTO dto
    ) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        boolean isGlobalAdmin = usuarioAutenticadoService.isAdmin();
        salaService.exigirAdminDaSala(salaId, usuario, isGlobalAdmin);
        SorteioAdminTodosResponseDTO res = sorteioService.executarManual(salaId, dto, usuario);
        return isGlobalAdmin ? res : ocultarParesParaOrganizador(res);
    }

    @POST
    @Path("/admin/refazer")
    public SorteioAdminTodosResponseDTO refazer(
        @PathParam("salaId") Long salaId,
        @Valid RefazerSorteioRequestDTO dto
    ) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        boolean isGlobalAdmin = usuarioAutenticadoService.isAdmin();
        salaService.exigirAdminDaSala(salaId, usuario, isGlobalAdmin);
        SorteioAdminTodosResponseDTO res = sorteioService.refazer(salaId, dto, usuario);
        return isGlobalAdmin ? res : ocultarParesParaOrganizador(res);
    }

    private SorteioAdminTodosResponseDTO ocultarParesParaOrganizador(SorteioAdminTodosResponseDTO res) {
        return new SorteioAdminTodosResponseDTO(
            res.salaId(),
            res.nomeSala(),
            res.rodada(),
            res.sorteadoEm(),
            List.of()
        );
    }
}
