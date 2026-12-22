package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.AdminCriarUsuarioRequestDTO;
import br.unitins.amigosecreto.dto.AdminEditarUsuarioRequestDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.dto.UsuarioAdminResponseDTO;
import br.unitins.amigosecreto.dto.UsuarioSalaResumoDTO;
import br.unitins.amigosecreto.exception.ConflictException;
import br.unitins.amigosecreto.exception.ResourceNotFoundException;
import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.ConviteEmail;
import br.unitins.amigosecreto.model.PapelSala;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.StatusConvite;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.ConviteEmailRepository;
import br.unitins.amigosecreto.repository.ParticipacaoSalaRepository;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.BffSessionStore;
import br.unitins.amigosecreto.security.KeycloakAuthGateway;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jboss.logging.Logger;

@ApplicationScoped
public class AdminUsuarioServiceImpl implements AdminUsuarioService {

    private static final Logger LOG = Logger.getLogger(AdminUsuarioServiceImpl.class);

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    ParticipacaoSalaRepository participacaoSalaRepository;

    @Inject
    ConviteEmailRepository conviteEmailRepository;

    @Inject
    KeycloakAuthGateway keycloakAuthGateway;

    @Inject
    BffSessionStore sessionStore;

    @Inject
    AuditoriaService auditoriaService;

    @Override
    @Transactional
    public PageResponse<UsuarioAdminResponseDTO> listar(String busca, int page, int pageSize) {
        return listarFiltrado(null, null, null, false, busca, page, pageSize);
    }

    @Override
    @Transactional
    public PageResponse<UsuarioAdminResponseDTO> listarFiltrado(
        Long salaId,
        PapelUsuario papel,
        Boolean ativo,
        boolean incluirTestes,
        String busca,
        int page,
        int pageSize
    ) {
        return listarFiltrado(salaId, papel, ativo, incluirTestes, false, busca, page, pageSize);
    }

    @Override
    @Transactional
    public PageResponse<UsuarioAdminResponseDTO> listarFiltrado(
        Long salaId,
        PapelUsuario papel,
        Boolean ativo,
        boolean incluirTestes,
        boolean somenteOrganizadores,
        String busca,
        int page,
        int pageSize
    ) {
        int safePage = PageResponse.sanitizePage(page);
        int safeSize = PageResponse.sanitizePageSize(pageSize);

        List<Usuario> usuarios = usuarioRepository.listarAdminFiltrado(
            salaId, papel, ativo, incluirTestes, somenteOrganizadores, busca, safePage, safeSize
        );
        long total = usuarioRepository.contarAdminFiltrado(
            salaId, papel, ativo, incluirTestes, somenteOrganizadores, busca
        );

        List<Long> ids = usuarios.stream().map(Usuario::getId).toList();
        Map<Long, List<UsuarioSalaResumoDTO>> salasPorUsuario = new HashMap<>();
        for (ParticipacaoSala ps : participacaoSalaRepository.listarAtivasPorUsuarios(ids)) {
            boolean ehCriador = ps.getSala().getCriadoPor() != null
                && ps.getSala().getCriadoPor().getId().equals(ps.getUsuario().getId());
            PapelSala papelEfetivo = ehCriador ? PapelSala.ADMIN_SALA : ps.getPapelSala();
            salasPorUsuario
                .computeIfAbsent(ps.getUsuario().getId(), k -> new ArrayList<>())
                .add(new UsuarioSalaResumoDTO(ps.getSala().getId(), ps.getSala().getNome(), papelEfetivo));
        }

        List<UsuarioAdminResponseDTO> items = usuarios.stream()
            .map(u -> UsuarioAdminResponseDTO.valueOf(u, salasPorUsuario.getOrDefault(u.getId(), List.of())))
            .toList();
        return PageResponse.of(items, safePage, safeSize, total);
    }

    @Override
    public UsuarioAdminResponseDTO criarUsuario(AdminCriarUsuarioRequestDTO dto, Usuario admin) {
        String nomeLimpo = dto.nomeCompleto().trim();
        String emailNormalizado = dto.email().trim().toLowerCase(Locale.ROOT);
        String telefoneE164 = TelefoneUtil.normalizarObrigatorio(dto.telefone());
        PapelUsuario papelAlvo = dto.papel();

        boolean jaExiste = QuarkusTransaction.requiringNew().call(
            () -> usuarioRepository.findByEmailIgnoreCase(emailNormalizado).isPresent()
        );
        if (jaExiste) {
            throw new ConflictException("Ja existe uma conta cadastrada com este e-mail.");
        }

        String keycloakId = keycloakAuthGateway.criarUsuarioParticipante(nomeLimpo, emailNormalizado, dto.senha());
        if (papelAlvo == PapelUsuario.ADMIN) {
            try {
                keycloakAuthGateway.promoverParaAdmin(keycloakId);
            } catch (RuntimeException ex) {
                keycloakAuthGateway.excluirUsuario(keycloakId);
                throw ex;
            }
        }

        try {
            return QuarkusTransaction.requiringNew().call(() -> {
                Usuario novo = new Usuario();
                novo.setKeycloakId(keycloakId);
                novo.setNomeCompleto(nomeLimpo);
                novo.setEmail(emailNormalizado);
                novo.setTelefone(telefoneE164);
                novo.setPapel(papelAlvo);
                novo.setPossuiSenhaLocal(true);
                usuarioRepository.persist(novo);

                Portfolio portfolio = new Portfolio();
                portfolio.setUsuario(novo);
                portfolio.setNomeExibicao(nomeLimpo.length() > 80 ? nomeLimpo.substring(0, 80) : nomeLimpo);
                portfolioRepository.persist(portfolio);

                List<ConviteEmail> pendentes = conviteEmailRepository.listarPendentesPorEmail(emailNormalizado);
                for (ConviteEmail c : pendentes) {
                    c.setStatus(StatusConvite.CADASTRADO);
                }

                Usuario adminRef = usuarioRepository.findById(admin.getId());
                auditoriaService.registrar(
                    adminRef,
                    null,
                    AcaoAuditoria.CRIAR_USUARIO_ADMIN,
                    "Usuario criado pelo admin: " + emailNormalizado + " (papel=" + papelAlvo + ")."
                );
                return UsuarioAdminResponseDTO.valueOf(novo, List.of());
            });
        } catch (RuntimeException ex) {
            keycloakAuthGateway.excluirUsuario(keycloakId);
            throw ex;
        }
    }

    @Override
    public UsuarioAdminResponseDTO editarUsuario(Long usuarioId, AdminEditarUsuarioRequestDTO dto, Usuario admin) {
        String nomeLimpo = dto.nomeCompleto().trim();
        String emailNormalizado = dto.email().trim().toLowerCase(Locale.ROOT);
        String telefoneE164 = (dto.telefone() != null && !dto.telefone().isBlank())
            ? TelefoneUtil.normalizarObrigatorio(dto.telefone())
            : null;
        PapelUsuario novoPapel = dto.papel();

        record EstadoAnterior(
            String keycloakId,
            String nomeAnterior,
            String emailAnterior,
            PapelUsuario papelAnterior,
            boolean contaTeste
        ) {}

        EstadoAnterior pre = QuarkusTransaction.requiringNew().call(() -> {
            Usuario alvo = buscarOuFalhar(usuarioId);
            if (admin.getId().equals(usuarioId) && novoPapel != PapelUsuario.ADMIN) {
                throw new ConflictException("O administrador nao pode remover o proprio papel de administrador.");
            }
            if (alvo.getPapel() == PapelUsuario.ADMIN && novoPapel == PapelUsuario.PARTICIPANTE
                && alvo.isAtivo() && usuarioRepository.contarAdminsAtivos() <= 1) {
                throw new ConflictException("Nao e possivel remover o papel do ultimo administrador ativo do sistema.");
            }
            var porEmail = usuarioRepository.findByEmailIgnoreCase(emailNormalizado);
            if (porEmail.isPresent() && !porEmail.get().getId().equals(usuarioId)) {
                throw new ConflictException("Ja existe outra conta cadastrada com este e-mail.");
            }
            return new EstadoAnterior(
                alvo.getKeycloakId(),
                alvo.getNomeCompleto(),
                alvo.getEmail(),
                alvo.getPapel(),
                alvo.isContaTeste()
            );
        });

        // Sincroniza dados e papel com Keycloak para contas reais
        boolean mudouPapel = pre.papelAnterior() != novoPapel;
        if (!pre.contaTeste()) {
            keycloakAuthGateway.atualizarDadosUsuario(pre.keycloakId(), nomeLimpo, emailNormalizado);
            if (mudouPapel) {
                if (novoPapel == PapelUsuario.ADMIN) {
                    keycloakAuthGateway.promoverParaAdmin(pre.keycloakId());
                } else {
                    keycloakAuthGateway.revogarAdmin(pre.keycloakId());
                }
            }
        }

        UsuarioAdminResponseDTO resultado = QuarkusTransaction.requiringNew().call(() -> {
            Usuario alvo = buscarOuFalhar(usuarioId);
            alvo.setNomeCompleto(nomeLimpo);
            alvo.setEmail(emailNormalizado);
            if (telefoneE164 != null) {
                alvo.setTelefone(telefoneE164);
            }
            alvo.setPapel(novoPapel);

            Usuario adminRef = usuarioRepository.findById(admin.getId());
            auditoriaService.registrar(
                adminRef,
                null,
                AcaoAuditoria.EDITAR_USUARIO_ADMIN,
                "Usuario ID " + usuarioId + " editado pelo admin (email=" + emailNormalizado + ", papel=" + novoPapel + ")."
            );

            List<UsuarioSalaResumoDTO> salas = participacaoSalaRepository.listarAtivasPorUsuarios(List.of(usuarioId))
                .stream()
                .map(ps -> new UsuarioSalaResumoDTO(ps.getSala().getId(), ps.getSala().getNome(), ps.getPapelSala()))
                .toList();
            return UsuarioAdminResponseDTO.valueOf(alvo, salas);
        });

        if (mudouPapel) {
            sessionStore.invalidarPorUsuarioId(usuarioId);
        }
        return resultado;
    }

    @Override
    @Transactional
    public UsuarioAdminResponseDTO desativar(Long usuarioId, Usuario admin) {
        if (admin.getId().equals(usuarioId)) {
            throw new ConflictException("O administrador nao pode desativar a propria conta.");
        }
        Usuario alvo = buscarOuFalhar(usuarioId);
        if (alvo.getPapel() == PapelUsuario.ADMIN && alvo.isAtivo() && usuarioRepository.contarAdminsAtivos() <= 1) {
            throw new ConflictException("Nao e possivel desativar o ultimo administrador ativo do sistema.");
        }
        keycloakAuthGateway.alterarStatusUsuario(alvo.getKeycloakId(), false);
        alvo.desativar();
        sessionStore.invalidarPorUsuarioId(alvo.getId());

        auditoriaService.registrar(
            admin,
            null,
            AcaoAuditoria.ALTERAR_STATUS_USUARIO,
            "Usuario ID " + usuarioId + " desativado."
        );
        return montarDtoComSalas(alvo);
    }

    @Override
    @Transactional
    public UsuarioAdminResponseDTO reativar(Long usuarioId, Usuario admin) {
        Usuario alvo = buscarOuFalhar(usuarioId);
        keycloakAuthGateway.alterarStatusUsuario(alvo.getKeycloakId(), true);
        alvo.reativar();

        auditoriaService.registrar(
            admin,
            null,
            AcaoAuditoria.ALTERAR_STATUS_USUARIO,
            "Usuario ID " + usuarioId + " reativado."
        );
        return montarDtoComSalas(alvo);
    }

    @Override
    public UsuarioAdminResponseDTO promoverAdmin(Long usuarioId, Usuario admin) {
        record PreValidacao(boolean jaAdmin, String keycloakId, UsuarioAdminResponseDTO dtoAtual) {}

        PreValidacao pre = QuarkusTransaction.requiringNew().call(() -> {
            Usuario alvo = buscarOuFalhar(usuarioId);
            if (!alvo.isAtivo()) {
                throw new ConflictException("Nao e possivel promover um usuario inativo para administrador.");
            }
            if (alvo.getPapel() == PapelUsuario.ADMIN) {
                return new PreValidacao(true, alvo.getKeycloakId(), UsuarioAdminResponseDTO.valueOf(alvo));
            }
            return new PreValidacao(false, alvo.getKeycloakId(), null);
        });

        if (pre.jaAdmin()) {
            return pre.dtoAtual();
        }

        // 1. Atualiza realm role no Keycloak
        keycloakAuthGateway.promoverParaAdmin(pre.keycloakId());

        // 2. Persiste no PostgreSQL + auditoria; compensa no Keycloak caso o banco falhe
        UsuarioAdminResponseDTO resultado;
        try {
            resultado = QuarkusTransaction.requiringNew().call(() -> {
                Usuario alvo = buscarOuFalhar(usuarioId);
                if (!alvo.isAtivo()) {
                    throw new ConflictException("Nao e possivel promover um usuario inativo para administrador.");
                }
                Usuario adminRef = usuarioRepository.findById(admin.getId());
                alvo.setPapel(PapelUsuario.ADMIN);
                // Mantem tutorialAdminConcluidoEm intacto (null se nunca concluiu, disparando o tutorial de Admin)
                auditoriaService.registrar(
                    adminRef,
                    null,
                    AcaoAuditoria.PROMOVER_ADMIN,
                    "Usuario ID " + usuarioId + " promovido para ADMIN por usuario ID " + admin.getId() + "."
                );
                return montarDtoComSalas(alvo);
            });
        } catch (RuntimeException ex) {
            try {
                keycloakAuthGateway.revogarAdmin(pre.keycloakId());
            } catch (Exception compEx) {
                LOG.errorf("Falha na compensacao Keycloak apos erro ao promover usuario ID %d.", usuarioId);
            }
            throw ex;
        }

        // 3. Invalida sessoes BFF antigas do usuario promovido para aplicar novos privilegios de forma limpa
        sessionStore.invalidarPorUsuarioId(usuarioId);
        return resultado;
    }

    @Override
    public UsuarioAdminResponseDTO revogarAdmin(Long usuarioId, Usuario admin) {
        if (admin.getId().equals(usuarioId)) {
            throw new ConflictException("O administrador nao pode revogar o proprio papel de administrador.");
        }

        record PreValidacao(boolean jaParticipante, String keycloakId, UsuarioAdminResponseDTO dtoAtual) {}

        PreValidacao pre = QuarkusTransaction.requiringNew().call(() -> {
            Usuario alvo = buscarOuFalhar(usuarioId);
            if (!alvo.isAtivo()) {
                throw new ConflictException("Nao e possivel revogar o papel de administrador de um usuario inativo.");
            }
            if (alvo.getPapel() == PapelUsuario.PARTICIPANTE) {
                return new PreValidacao(true, alvo.getKeycloakId(), UsuarioAdminResponseDTO.valueOf(alvo));
            }
            if (usuarioRepository.contarAdminsAtivos() <= 1) {
                throw new ConflictException("Nao e possivel revogar o ultimo administrador ativo do sistema.");
            }
            return new PreValidacao(false, alvo.getKeycloakId(), null);
        });

        if (pre.jaParticipante()) {
            return pre.dtoAtual();
        }

        // 1. Remove role ADMIN (garantindo PARTICIPANTE) no Keycloak
        keycloakAuthGateway.revogarAdmin(pre.keycloakId());

        // 2. Persiste no PostgreSQL + auditoria; compensa no Keycloak caso o banco falhe
        UsuarioAdminResponseDTO resultado;
        try {
            resultado = QuarkusTransaction.requiringNew().call(() -> {
                Usuario alvo = buscarOuFalhar(usuarioId);
                if (!alvo.isAtivo()) {
                    throw new ConflictException("Nao e possivel revogar o papel de administrador de um usuario inativo.");
                }
                if (usuarioRepository.contarAdminsAtivos() <= 1) {
                    throw new ConflictException("Nao e possivel revogar o ultimo administrador ativo do sistema.");
                }
                Usuario adminRef = usuarioRepository.findById(admin.getId());
                alvo.setPapel(PapelUsuario.PARTICIPANTE);
                auditoriaService.registrar(
                    adminRef,
                    null,
                    AcaoAuditoria.REVOGAR_ADMIN,
                    "Papel ADMIN revogado do usuario ID " + usuarioId + " por usuario ID " + admin.getId() + "."
                );
                return montarDtoComSalas(alvo);
            });
        } catch (RuntimeException ex) {
            try {
                keycloakAuthGateway.promoverParaAdmin(pre.keycloakId());
            } catch (Exception compEx) {
                LOG.errorf("Falha na compensacao Keycloak apos erro ao revogar ADMIN do usuario ID %d.", usuarioId);
            }
            throw ex;
        }

        // 3. Invalida imediatamente sessoes BFF ativas do usuario alvo (revogacao imediata)
        sessionStore.invalidarPorUsuarioId(usuarioId);
        return resultado;
    }

    private UsuarioAdminResponseDTO montarDtoComSalas(Usuario alvo) {
        List<UsuarioSalaResumoDTO> salas = participacaoSalaRepository.listarAtivasPorUsuarios(List.of(alvo.getId()))
            .stream()
            .map(ps -> {
                boolean ehCriador = ps.getSala().getCriadoPor() != null
                    && ps.getSala().getCriadoPor().getId().equals(alvo.getId());
                PapelSala papelEfetivo = ehCriador ? PapelSala.ADMIN_SALA : ps.getPapelSala();
                return new UsuarioSalaResumoDTO(ps.getSala().getId(), ps.getSala().getNome(), papelEfetivo);
            })
            .toList();
        return UsuarioAdminResponseDTO.valueOf(alvo, salas);
    }

    private Usuario buscarOuFalhar(Long usuarioId) {
        Usuario u = usuarioRepository.findById(usuarioId);
        if (u == null) {
            throw new ResourceNotFoundException("Usuario nao encontrado.");
        }
        return u;
    }
}
