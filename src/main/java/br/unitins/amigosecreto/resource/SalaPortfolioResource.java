package br.unitins.amigosecreto.resource;

import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.dto.PortfolioResponseDTO;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.security.UsuarioAutenticadoService;
import br.unitins.amigosecreto.service.ArmazenamentoFotoService;
import br.unitins.amigosecreto.service.PortfolioService;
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

@Path("/api/salas/{salaId}/portfolios")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class SalaPortfolioResource {

    @Inject
    PortfolioService portfolioService;

    @Inject
    UsuarioAutenticadoService usuarioAutenticadoService;

    @GET
    public PageResponse<PortfolioResponseDTO> listarDaSala(
        @PathParam("salaId") Long salaId,
        @QueryParam("busca") String busca,
        @QueryParam("page") @DefaultValue("0") int page,
        @QueryParam("pageSize") @DefaultValue("20") int pageSize
    ) {
        Usuario solicitante = usuarioAutenticadoService.exigirUsuarioAtivo();
        return portfolioService.listarDaSala(
            salaId,
            busca,
            solicitante,
            usuarioAutenticadoService.isAdmin(),
            page,
            pageSize
        );
    }

    @GET
    @Path("/{usuarioId}")
    public PortfolioResponseDTO buscarDaSala(
        @PathParam("salaId") Long salaId,
        @PathParam("usuarioId") Long usuarioId
    ) {
        Usuario solicitante = usuarioAutenticadoService.exigirUsuarioAtivo();
        return portfolioService.buscarDaSala(salaId, usuarioId, solicitante, usuarioAutenticadoService.isAdmin());
    }

    @GET
    @Path("/{usuarioId}/foto")
    @Produces({"image/jpeg", "image/png", "image/webp", MediaType.APPLICATION_OCTET_STREAM})
    public Response baixarFotoDaSala(
        @PathParam("salaId") Long salaId,
        @PathParam("usuarioId") Long usuarioId
    ) {
        Usuario solicitante = usuarioAutenticadoService.exigirUsuarioAtivo();
        ArmazenamentoFotoService.ConteudoFoto foto = portfolioService.baixarFotoDaSala(
            salaId,
            usuarioId,
            solicitante,
            usuarioAutenticadoService.isAdmin()
        );
        return Response.ok(foto.bytes(), foto.contentType())
            .header("X-Content-Type-Options", "nosniff")
            .header("Cache-Control", "private, max-age=300")
            .build();
    }
}
