package br.unitins.amigosecreto.resource;

import br.unitins.amigosecreto.dto.AlterarPrazoRequestDTO;
import br.unitins.amigosecreto.dto.ConfiguracaoLembreteRequestDTO;
import br.unitins.amigosecreto.dto.ConfiguracaoLembreteResponseDTO;
import br.unitins.amigosecreto.dto.DisparoLembreteRequestDTO;
import br.unitins.amigosecreto.dto.DisparoLembreteResponseDTO;
import br.unitins.amigosecreto.dto.EntrarSalaRequestDTO;
import br.unitins.amigosecreto.dto.ExcluirSalaRequestDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.dto.SalaRequestDTO;
import br.unitins.amigosecreto.dto.SalaResponseDTO;
import br.unitins.amigosecreto.dto.SalaUpdateRequestDTO;
import br.unitins.amigosecreto.dto.StatusCanaisLembreteResponseDTO;
import br.unitins.amigosecreto.dto.WhatsAppDestinatarioDTO;
import br.unitins.amigosecreto.exception.ValidationException;
import br.unitins.amigosecreto.model.CategoriaDestinatarioLembrete;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.security.LoginRateLimitService;
import br.unitins.amigosecreto.security.UsuarioAutenticadoService;
import br.unitins.amigosecreto.service.LembreteService;
import br.unitins.amigosecreto.service.SalaService;
import io.quarkus.security.Authenticated;
import io.vertx.core.http.HttpServerRequest;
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
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Path("/api/salas")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Authenticated
public class SalaResource {

    @Inject
    SalaService salaService;

    @Inject
    LembreteService lembreteService;

    @Inject
    UsuarioAutenticadoService usuarioAutenticadoService;

    @Inject
    LoginRateLimitService rateLimitService;

    /**
     * Qualquer usuario autenticado pode criar uma sala e torna-se automaticamente ADMIN_SALA dela.
     */
    @POST
    public Response criar(@Valid SalaRequestDTO dto) {
        Usuario criador = usuarioAutenticadoService.exigirUsuarioAtivo();
        SalaResponseDTO criada = salaService.criar(dto, criador);
        return Response.status(Response.Status.CREATED).entity(criada).build();
    }

    @GET
    public PageResponse<SalaResponseDTO> listar(
        @QueryParam("page") @DefaultValue("0") int page,
        @QueryParam("pageSize") @DefaultValue("20") int pageSize
    ) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return salaService.listar(usuario, usuarioAutenticadoService.isAdmin(), page, pageSize);
    }

    @GET
    @Path("/{salaId}")
    public SalaResponseDTO buscarDetalhes(@PathParam("salaId") Long salaId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        return salaService.buscarDetalhes(salaId, usuario, usuarioAutenticadoService.isAdmin());
    }

    @PUT
    @Path("/{salaId}")
    public SalaResponseDTO atualizar(@PathParam("salaId") Long salaId, @Valid SalaUpdateRequestDTO dto) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        return salaService.atualizar(salaId, dto, usuario);
    }

    @PATCH
    @Path("/{salaId}/prazo")
    public SalaResponseDTO alterarPrazo(@PathParam("salaId") Long salaId, @Valid AlterarPrazoRequestDTO dto) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        return salaService.alterarPrazo(salaId, dto, usuario);
    }

    @POST
    @Path("/{salaId}/convite/rotacionar")
    public SalaResponseDTO rotacionarCodigo(@PathParam("salaId") Long salaId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        return salaService.rotacionarCodigoConvite(salaId, usuario);
    }

    @POST
    @Path("/{salaId}/excluir")
    public Response excluirSala(
        @PathParam("salaId") Long salaId,
        @Valid ExcluirSalaRequestDTO dto,
        @Context HttpServerRequest request
    ) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        rateLimitService.verificarLogin("excluir-sala:" + usuario.getId() + ":" + rateLimitService.extrairIpCliente(request));
        salaService.excluirSala(salaId, dto, usuario);
        return Response.noContent().build();
    }

    @POST
    @Path("/entrar")
    public SalaResponseDTO entrarComCodigo(@Valid EntrarSalaRequestDTO dto, @Context HttpServerRequest request) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        rateLimitService.verificarEntrarSala(usuario.getId() + ":" + rateLimitService.extrairIpCliente(request));
        return salaService.entrarComCodigo(dto, usuario);
    }

    @GET
    @Path("/{salaId}/lembretes/status-canais")
    public StatusCanaisLembreteResponseDTO obterStatusCanais(@PathParam("salaId") Long salaId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        return lembreteService.obterStatusCanais();
    }

    @GET
    @Path("/{salaId}/lembretes/configuracao")
    public ConfiguracaoLembreteResponseDTO obterConfiguracaoLembretes(@PathParam("salaId") Long salaId) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        return lembreteService.obterConfiguracao(salaId);
    }

    @PUT
    @Path("/{salaId}/lembretes/configuracao")
    public ConfiguracaoLembreteResponseDTO atualizarConfiguracaoLembretes(
        @PathParam("salaId") Long salaId,
        @Valid ConfiguracaoLembreteRequestDTO dto
    ) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        return lembreteService.atualizarConfiguracao(salaId, dto, usuario);
    }

    @GET
    @Path("/{salaId}/lembretes/whatsapp-fila")
    public List<WhatsAppDestinatarioDTO> listarFilaWhatsapp(
        @PathParam("salaId") Long salaId,
        @QueryParam("publicoAlvo") List<String> publicoAlvoRaw,
        @QueryParam("mensagemPersonalizada") String mensagemPersonalizada
    ) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        Set<CategoriaDestinatarioLembrete> filtro = parseCategoriasQuery(publicoAlvoRaw);
        return lembreteService.listarFilaWhatsapp(salaId, filtro, mensagemPersonalizada);
    }

    @POST
    @Path("/{salaId}/lembretes/disparar")
    @Consumes(MediaType.WILDCARD)
    public DisparoLembreteResponseDTO dispararLembretes(
        @PathParam("salaId") Long salaId,
        @Valid DisparoLembreteRequestDTO dto
    ) {
        Usuario usuario = usuarioAutenticadoService.exigirUsuarioAtivo();
        salaService.exigirAdminDaSala(salaId, usuario, usuarioAutenticadoService.isAdmin());
        rateLimitService.verificarDisparoLembreteManual(salaId);
        return lembreteService.dispararManual(salaId, dto, usuario);
    }

    private Set<CategoriaDestinatarioLembrete> parseCategoriasQuery(List<String> rawList) {
        if (rawList == null || rawList.isEmpty()) {
            return null;
        }
        EnumSet<CategoriaDestinatarioLembrete> set = EnumSet.noneOf(CategoriaDestinatarioLembrete.class);
        for (String item : rawList) {
            if (item == null || item.isBlank()) {
                continue;
            }
            for (String token : item.split(",")) {
                String clean = token.trim().toUpperCase(Locale.ROOT);
                if (clean.isEmpty()) {
                    continue;
                }
                try {
                    set.add(CategoriaDestinatarioLembrete.valueOf(clean));
                } catch (IllegalArgumentException ex) {
                    throw new ValidationException(
                        "publicoAlvo",
                        "Categoria invalida: " + clean + ". Valores aceitos: PENDENTE, SEM_CONTA, CONFIRMADO."
                    );
                }
            }
        }
        return set.isEmpty() ? null : set;
    }
}
