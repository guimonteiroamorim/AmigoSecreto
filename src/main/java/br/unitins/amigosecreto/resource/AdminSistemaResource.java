package br.unitins.amigosecreto.resource;

import br.unitins.amigosecreto.dto.AdminSalaResumoResponseDTO;
import br.unitins.amigosecreto.dto.AuditoriaEventoResponseDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.exception.ValidationException;
import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.AuditoriaEvento;
import br.unitins.amigosecreto.repository.AuditoriaEventoRepository;
import br.unitins.amigosecreto.repository.ParticipacaoSalaRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.security.UsuarioAutenticadoService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import java.util.Locale;

/**
 * Consultas globais exclusivas do Admin do Sistema (todas as salas e historico de auditoria).
 */
@Path("/api/admin")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("ADMIN")
public class AdminSistemaResource {

    @Inject
    SalaRepository salaRepository;

    @Inject
    ParticipacaoSalaRepository participacaoSalaRepository;

    @Inject
    AuditoriaEventoRepository auditoriaEventoRepository;

    @Inject
    UsuarioAutenticadoService usuarioAutenticadoService;

    @GET
    @Path("/salas")
    @Transactional
    public List<AdminSalaResumoResponseDTO> listarTodasSalas() {
        usuarioAutenticadoService.exigirUsuarioAtivo();
        return salaRepository.listarTodasAtivasOrdenadas().stream()
            .map(s -> new AdminSalaResumoResponseDTO(
                s.getId(),
                s.getNome(),
                s.getStatus(),
                s.isModoTeste(),
                participacaoSalaRepository.contarConfirmadosAtivosPorSala(s.getId())
            ))
            .toList();
    }

    @GET
    @Path("/auditoria")
    @Transactional
    public PageResponse<AuditoriaEventoResponseDTO> listarAuditoria(
        @QueryParam("salaId") Long salaId,
        @QueryParam("acao") String acaoRaw,
        @QueryParam("page") @DefaultValue("0") int page,
        @QueryParam("pageSize") @DefaultValue("30") int pageSize
    ) {
        usuarioAutenticadoService.exigirUsuarioAtivo();
        int safePage = PageResponse.sanitizePage(page);
        int safeSize = PageResponse.sanitizePageSize(pageSize);
        AcaoAuditoria acao = parseAcao(acaoRaw);

        List<AuditoriaEvento> eventos = auditoriaEventoRepository.listarFiltrado(salaId, acao, safePage, safeSize);
        long total = auditoriaEventoRepository.contarFiltrado(salaId, acao);
        List<AuditoriaEventoResponseDTO> items = eventos.stream()
            .map(AuditoriaEventoResponseDTO::valueOf)
            .toList();
        return PageResponse.of(items, safePage, safeSize, total);
    }

    private AcaoAuditoria parseAcao(String raw) {
        if (raw == null || raw.isBlank() || "all".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        try {
            return AcaoAuditoria.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("acao", "Acao de auditoria invalida: " + raw);
        }
    }
}
