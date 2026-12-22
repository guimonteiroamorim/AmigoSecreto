package br.unitins.amigosecreto.resource;

import br.unitins.amigosecreto.dto.HistoricoSalaResponseDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.security.UsuarioAutenticadoService;
import br.unitins.amigosecreto.service.ArmazenamentoFotoService;
import br.unitins.amigosecreto.service.HistoricoService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/historico")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class HistoricoResource {

    @Inject
    HistoricoService historicoService;

    @Inject
    UsuarioAutenticadoService usuarioAutenticadoService;

    @GET
    public PageResponse<HistoricoSalaResponseDTO> listarMeuHistorico(
        @QueryParam("incluirSubstituidas") @DefaultValue("false") boolean incluirSubstituidas,
        @QueryParam("page") @DefaultValue("0") int page,
        @QueryParam("pageSize") @DefaultValue("20") int pageSize
    ) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return historicoService.listarMeuHistorico(usuario, incluirSubstituidas, page, pageSize);
    }

    @GET
    @Path("/{historicoId}/meu-amigo/foto")
    @Produces({"image/jpeg", "image/png", "image/webp", MediaType.APPLICATION_OCTET_STREAM})
    public Response baixarFotoMeuAmigo(@PathParam("historicoId") Long historicoId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        ArmazenamentoFotoService.ConteudoFoto foto = historicoService.baixarFotoMeuAmigo(historicoId, usuario);
        return Response.ok(foto.bytes(), foto.contentType())
            .header("X-Content-Type-Options", "nosniff")
            .header("Cache-Control", "private, max-age=300")
            .build();
    }
}
