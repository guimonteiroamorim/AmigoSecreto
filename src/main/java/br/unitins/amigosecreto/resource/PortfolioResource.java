package br.unitins.amigosecreto.resource;

import br.unitins.amigosecreto.dto.PortfolioRequestDTO;
import br.unitins.amigosecreto.dto.PortfolioResponseDTO;
import br.unitins.amigosecreto.exception.ValidationException;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.security.UsuarioAutenticadoService;
import br.unitins.amigosecreto.service.ArmazenamentoFotoService;
import br.unitins.amigosecreto.service.PortfolioService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.io.IOException;
import java.nio.file.Files;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

@Path("/api/portfolio/meu")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class PortfolioResource {

    @Inject
    PortfolioService portfolioService;

    @Inject
    UsuarioAutenticadoService usuarioAutenticadoService;

    @GET
    public PortfolioResponseDTO buscarMeu() {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return portfolioService.buscarMeu(usuario);
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    public PortfolioResponseDTO atualizarMeu(@Valid PortfolioRequestDTO dto) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return portfolioService.atualizarMeu(dto, usuario);
    }

    @POST
    @Path("/foto")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public PortfolioResponseDTO uploadFoto(@RestForm("arquivo") FileUpload arquivo) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        if (arquivo == null || arquivo.uploadedFile() == null) {
            throw new ValidationException("arquivo", "Arquivo de imagem obrigatorio no campo 'arquivo'.");
        }
        try {
            byte[] bytes = Files.readAllBytes(arquivo.uploadedFile());
            return portfolioService.atualizarFoto(usuario, bytes, arquivo.contentType());
        } catch (IOException ex) {
            throw new ValidationException("arquivo", "Nao foi possivel ler o arquivo enviado.");
        }
    }

    @GET
    @Path("/foto")
    @Produces({"image/jpeg", "image/png", "image/webp", MediaType.APPLICATION_OCTET_STREAM})
    public Response baixarMinhaFoto() {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        ArmazenamentoFotoService.ConteudoFoto foto = portfolioService.baixarMinhaFoto(usuario);
        return Response.ok(foto.bytes(), foto.contentType())
            .header("X-Content-Type-Options", "nosniff")
            .header("Cache-Control", "private, max-age=300")
            .build();
    }

    @DELETE
    @Path("/foto")
    public Response removerFoto() {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        portfolioService.removerFoto(usuario);
        return Response.noContent().build();
    }
}
