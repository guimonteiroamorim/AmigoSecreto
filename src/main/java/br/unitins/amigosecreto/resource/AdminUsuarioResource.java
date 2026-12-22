package br.unitins.amigosecreto.resource;

import br.unitins.amigosecreto.dto.AdminCriarUsuarioRequestDTO;
import br.unitins.amigosecreto.dto.AdminEditarUsuarioRequestDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.dto.UsuarioAdminResponseDTO;
import br.unitins.amigosecreto.exception.ValidationException;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.security.UsuarioAutenticadoService;
import br.unitins.amigosecreto.service.AdminUsuarioService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.Locale;

@Path("/api/admin/usuarios")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("ADMIN")
public class AdminUsuarioResource {

    @Inject
    AdminUsuarioService adminUsuarioService;

    @Inject
    UsuarioAutenticadoService usuarioAutenticadoService;

    @GET
    public PageResponse<UsuarioAdminResponseDTO> listar(
        @QueryParam("salaId") Long salaId,
        @QueryParam("papel") String papelRaw,
        @QueryParam("ativo") Boolean ativo,
        @QueryParam("incluirTestes") @DefaultValue("false") boolean incluirTestes,
        @QueryParam("somenteOrganizadores") @DefaultValue("false") boolean somenteOrganizadores,
        @QueryParam("busca") String busca,
        @QueryParam("page") @DefaultValue("0") int page,
        @QueryParam("pageSize") @DefaultValue("50") int pageSize
    ) {
        usuarioAutenticadoService.exigirUsuarioAtivo();
        PapelUsuario papel = parsePapel(papelRaw);
        return adminUsuarioService.listarFiltrado(
            salaId, papel, ativo, incluirTestes, somenteOrganizadores, busca, page, pageSize
        );
    }

    @POST
    public Response criar(@Valid AdminCriarUsuarioRequestDTO dto) {
        Usuario admin = usuarioAutenticadoService.exigirUsuarioAtivo();
        UsuarioAdminResponseDTO criado = adminUsuarioService.criarUsuario(dto, admin);
        return Response.status(Response.Status.CREATED).entity(criado).build();
    }

    @PUT
    @Path("/{id}")
    public UsuarioAdminResponseDTO editar(@PathParam("id") Long id, @Valid AdminEditarUsuarioRequestDTO dto) {
        Usuario admin = usuarioAutenticadoService.exigirUsuarioAtivo();
        return adminUsuarioService.editarUsuario(id, dto, admin);
    }

    @PATCH
    @Path("/{id}/desativar")
    @Consumes(MediaType.WILDCARD)
    public UsuarioAdminResponseDTO desativar(@PathParam("id") Long id) {
        Usuario admin = usuarioAutenticadoService.exigirUsuarioAtivo();
        return adminUsuarioService.desativar(id, admin);
    }

    @PATCH
    @Path("/{id}/reativar")
    @Consumes(MediaType.WILDCARD)
    public UsuarioAdminResponseDTO reativar(@PathParam("id") Long id) {
        Usuario admin = usuarioAutenticadoService.exigirUsuarioAtivo();
        return adminUsuarioService.reativar(id, admin);
    }

    @PATCH
    @Path("/{id}/promover-admin")
    @Consumes(MediaType.WILDCARD)
    public UsuarioAdminResponseDTO promoverAdmin(@PathParam("id") Long id) {
        Usuario admin = usuarioAutenticadoService.exigirUsuarioAtivo();
        return adminUsuarioService.promoverAdmin(id, admin);
    }

    @PATCH
    @Path("/{id}/revogar-admin")
    @Consumes(MediaType.WILDCARD)
    public UsuarioAdminResponseDTO revogarAdmin(@PathParam("id") Long id) {
        Usuario admin = usuarioAutenticadoService.exigirUsuarioAtivo();
        return adminUsuarioService.revogarAdmin(id, admin);
    }

    private PapelUsuario parsePapel(String raw) {
        if (raw == null || raw.isBlank() || "all".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        try {
            return PapelUsuario.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("papel", "Papel invalido. Use ADMIN ou PARTICIPANTE.");
        }
    }
}
