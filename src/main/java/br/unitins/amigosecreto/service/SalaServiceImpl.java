package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.AlterarPrazoRequestDTO;
import br.unitins.amigosecreto.dto.EntrarSalaRequestDTO;
import br.unitins.amigosecreto.dto.ExcluirSalaRequestDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.dto.SalaRequestDTO;
import br.unitins.amigosecreto.dto.SalaResponseDTO;
import br.unitins.amigosecreto.dto.SalaUpdateRequestDTO;
import br.unitins.amigosecreto.exception.ConflictException;
import br.unitins.amigosecreto.exception.ForbiddenOperationException;
import br.unitins.amigosecreto.exception.ResourceNotFoundException;
import br.unitins.amigosecreto.exception.UnauthorizedOperationException;
import br.unitins.amigosecreto.exception.ValidationException;
import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.PapelSala;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusConvite;
import br.unitins.amigosecreto.model.StatusSala;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.ConviteEmailRepository;
import br.unitins.amigosecreto.repository.ParticipacaoSalaRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.KeycloakAuthGateway;
import br.unitins.amigosecreto.security.TokenHashUtil;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@ApplicationScoped
public class SalaServiceImpl implements SalaService {

    @Inject
    SalaRepository salaRepository;

    @Inject
    ParticipacaoSalaRepository participacaoSalaRepository;

    @Inject
    ConviteEmailRepository conviteEmailRepository;

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    KeycloakAuthGateway keycloakAuthGateway;

    @Inject
    AuditoriaService auditoriaService;

    @Inject
    HistoricoService historicoService;

    @Override
    @Transactional
    public SalaResponseDTO criar(SalaRequestDTO dto, Usuario criador) {
        OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);
        if (!dto.prazoConfirmacao().isAfter(agora)) {
            throw new ValidationException("prazoConfirmacao", "O prazo de confirmacao deve estar no futuro.");
        }

        Sala sala = new Sala();
        aplicarDados(sala, dto.nome(), dto.descricao(), dto.minimoParticipantes(), dto.lembretesDiasAntes());
        sala.setPrazoConfirmacao(dto.prazoConfirmacao().withOffsetSameInstant(ZoneOffset.UTC));
        sala.setCodigoConvite(gerarCodigoUnico());
        sala.setStatus(StatusSala.ABERTA);
        sala.setNumeroRodada(0);
        sala.setCriadoPor(criador);
        salaRepository.persist(sala);

        // Criador entra automaticamente na sala como ADMIN_SALA ja confirmado
        ParticipacaoSala participacaoCriador = new ParticipacaoSala();
        participacaoCriador.setSala(sala);
        participacaoCriador.setUsuario(criador);
        participacaoCriador.setPapelSala(PapelSala.ADMIN_SALA);
        participacaoCriador.setConfirmado(Boolean.TRUE);
        participacaoCriador.setConfirmadoEm(agora);
        participacaoSalaRepository.persist(participacaoCriador);

        boolean isGlobalAdmin = criador.getPapel() == PapelUsuario.ADMIN;
        return montarDto(sala, criador, isGlobalAdmin);
    }

    @Override
    @Transactional
    public PageResponse<SalaResponseDTO> listar(Usuario usuario, boolean isAdmin, int page, int pageSize) {
        int safePage = PageResponse.sanitizePage(page);
        int safeSize = PageResponse.sanitizePageSize(pageSize);

        List<Sala> salas = isAdmin
            ? salaRepository.listarTodasAtivasPaginado(safePage, safeSize)
            : salaRepository.listarDoUsuarioPaginado(usuario.getId(), safePage, safeSize);
        long total = isAdmin
            ? salaRepository.contarTodasAtivas()
            : salaRepository.contarDoUsuario(usuario.getId());

        List<SalaResponseDTO> items = salas.stream()
            .map(s -> montarDto(s, usuario, isAdmin))
            .toList();

        return PageResponse.of(items, safePage, safeSize, total);
    }

    @Override
    @Transactional
    public SalaResponseDTO buscarDetalhes(Long salaId, Usuario usuario, boolean isAdmin) {
        Sala sala = buscarAtivaOuFalhar(salaId);
        validarAcessoSala(salaId, usuario, isAdmin);
        return montarDto(sala, usuario, isAdmin);
    }

    @Override
    @Transactional
    public SalaResponseDTO atualizar(Long salaId, SalaUpdateRequestDTO dto, Usuario solicitante) {
        Sala sala = buscarAtivaOuFalhar(salaId);
        if (sala.getStatus() != StatusSala.ABERTA) {
            throw new ConflictException("Somente salas com status ABERTA podem ter configuracoes editadas.");
        }
        aplicarDados(sala, dto.nome(), dto.descricao(), dto.minimoParticipantes(), dto.lembretesDiasAntes());
        boolean isGlobalAdmin = solicitante.getPapel() == PapelUsuario.ADMIN;
        return montarDto(sala, solicitante, isGlobalAdmin);
    }

    @Override
    @Transactional
    public SalaResponseDTO alterarPrazo(Long salaId, AlterarPrazoRequestDTO dto, Usuario solicitante) {
        Sala sala = salaRepository.findAtivaByIdComLock(salaId)
            .orElseThrow(() -> new ResourceNotFoundException("Sala nao encontrada."));

        if (sala.getStatus() != StatusSala.ABERTA) {
            throw new ConflictException(
                "Nao e possivel alterar o prazo de uma sala que ja foi sorteada ou encerrada. "
                    + "Para um novo sorteio, utilize a opcao de refazer sorteio."
            );
        }

        OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime novoPrazoUtc = dto.prazoConfirmacao().withOffsetSameInstant(ZoneOffset.UTC);
        if (!novoPrazoUtc.isAfter(agora)) {
            throw new ValidationException("prazoConfirmacao", "O novo prazo de confirmacao deve estar no futuro.");
        }

        OffsetDateTime prazoAnterior = sala.getPrazoConfirmacao();
        sala.setPrazoConfirmacao(novoPrazoUtc);

        auditoriaService.registrar(
            solicitante,
            sala,
            AcaoAuditoria.ALTERAR_PRAZO,
            "Prazo alterado de " + prazoAnterior + " para " + novoPrazoUtc
        );

        boolean isGlobalAdmin = solicitante.getPapel() == PapelUsuario.ADMIN;
        return montarDto(sala, solicitante, isGlobalAdmin);
    }

    @Override
    @Transactional
    public SalaResponseDTO rotacionarCodigoConvite(Long salaId, Usuario solicitante) {
        Sala sala = buscarAtivaOuFalhar(salaId);
        OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);
        if (sala.getStatus() != StatusSala.ABERTA || !sala.getPrazoConfirmacao().isAfter(agora)) {
            throw new ConflictException("O prazo desta sala ja encerrou ou o sorteio ja aconteceu; o codigo de convite esta bloqueado.");
        }
        sala.setCodigoConvite(gerarCodigoUnico());
        boolean isGlobalAdmin = solicitante.getPapel() == PapelUsuario.ADMIN;
        return montarDto(sala, solicitante, isGlobalAdmin);
    }

    @Override
    @Transactional
    public SalaResponseDTO entrarComCodigo(EntrarSalaRequestDTO dto, Usuario usuario) {
        String codigo = dto.codigoConvite().trim().toUpperCase(Locale.ROOT);
        Sala sala = salaRepository.findByCodigoConvite(codigo)
            .orElseThrow(() -> new ResourceNotFoundException("Codigo de convite invalido ou sala inexistente."));

        OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);
        if (sala.getStatus() != StatusSala.ABERTA) {
            throw new ConflictException("Esta sala nao aceita novos participantes no status atual (" + sala.getStatus() + ").");
        }
        if (!sala.getPrazoConfirmacao().isAfter(agora)) {
            throw new ConflictException("O prazo para entrar nesta sala ja encerrou.");
        }
        Optional<ParticipacaoSala> existenteOpt = participacaoSalaRepository.findBySalaEUsuario(sala.getId(), usuario.getId());
        if (existenteOpt.isPresent()) {
            ParticipacaoSala ps = existenteOpt.get();
            if (!ps.isAtivo()) {
                ps.reativar();
            }
            // Regra de negocio: entrar na sala ja confirma a participacao automaticamente
            ps.setConfirmado(Boolean.TRUE);
            if (ps.getConfirmadoEm() == null) {
                ps.setConfirmadoEm(agora);
            }
        } else {
            ParticipacaoSala ps = new ParticipacaoSala();
            ps.setSala(sala);
            ps.setUsuario(usuario);
            boolean ehCriador = sala.getCriadoPor() != null && sala.getCriadoPor().getId().equals(usuario.getId());
            ps.setPapelSala(ehCriador ? PapelSala.ADMIN_SALA : PapelSala.PARTICIPANTE);
            ps.setConfirmado(Boolean.TRUE);
            ps.setConfirmadoEm(agora);
            participacaoSalaRepository.persist(ps);
        }

        conviteEmailRepository.findAtivoBySalaEEmail(sala.getId(), usuario.getEmail())
            .ifPresent(c -> c.setStatus(StatusConvite.CADASTRADO));

        return montarDto(sala, usuario, usuario.getPapel() == PapelUsuario.ADMIN);
    }

    @Override
    public void excluirSala(Long salaId, ExcluirSalaRequestDTO dto, Usuario solicitante) {
        record PreCheck(Long salaId, String nomeSala, String emailSolicitante, boolean possuiSenhaLocal) {}

        PreCheck check = QuarkusTransaction.requiringNew().call(() -> {
            Sala sala = buscarAtivaOuFalhar(salaId);
            if (sala.getCriadoPor() == null || !sala.getCriadoPor().getId().equals(solicitante.getId())) {
                throw new ForbiddenOperationException("Apenas o organizador criador desta sala pode exclui-la.");
            }
            if (sala.isModoTeste()) {
                throw new ConflictException("Salas de Modo de Teste devem ser encerradas pelo botao 'Sair do modo de teste'.");
            }
            Usuario gerenciado = usuarioRepository.findById(solicitante.getId());
            if (gerenciado == null || !gerenciado.isAtivo()) {
                throw new ForbiddenOperationException("Conta inativa.");
            }
            boolean usaSenha = gerenciado.isPossuiSenhaLocal() || gerenciado.getGoogleSub() == null;
            return new PreCheck(sala.getId(), sala.getNome(), gerenciado.getEmail(), usaSenha);
        });

        // 1. Validacao de identidade fora da transacao de banco
        if (check.possuiSenhaLocal()) {
            if (dto == null || dto.senha() == null || dto.senha().isBlank()) {
                throw new ValidationException("senha", "Informe sua senha atual para confirmar a exclusao da sala.");
            }
            try {
                keycloakAuthGateway.validarSenhaAtual(check.emailSolicitante(), dto.senha());
            } catch (UnauthorizedOperationException ex) {
                throw new ForbiddenOperationException("Senha incorreta. A sala nao foi excluida.");
            }
        } else {
            String confirmacao = dto != null && dto.confirmacaoNomeSala() != null ? dto.confirmacaoNomeSala().trim() : "";
            if (!confirmacao.equalsIgnoreCase(check.nomeSala().trim())) {
                throw new ValidationException(
                    "confirmacaoNomeSala",
                    "Digite exatamente o nome da sala (" + check.nomeSala() + ") para confirmar a exclusao."
                );
            }
        }

        // 2. Exclusao em cascata preservando auditoria_evento (sala_id = null + sala_nome_snapshot)
        QuarkusTransaction.requiringNew().run(() -> {
            Sala sala = salaRepository.findAtivaByIdComLock(salaId)
                .orElseThrow(() -> new ResourceNotFoundException("Sala nao encontrada."));
            if (sala.getCriadoPor() == null || !sala.getCriadoPor().getId().equals(solicitante.getId())) {
                throw new ForbiddenOperationException("Apenas o organizador criador desta sala pode exclui-la.");
            }
            String nomeSala = sala.getNome();
            EntityManager em = salaRepository.getEntityManager();

            em.createQuery("UPDATE AuditoriaEvento ae SET ae.sala = null, ae.salaNomeSnapshot = COALESCE(ae.salaNomeSnapshot, :nome) WHERE ae.sala.id = :salaId")
                .setParameter("nome", nomeSala)
                .setParameter("salaId", salaId)
                .executeUpdate();

            Usuario autorRef = usuarioRepository.findById(solicitante.getId());
            auditoriaService.registrarSemSala(
                autorRef,
                nomeSala,
                AcaoAuditoria.EXCLUIR_SALA,
                "Sala excluida definitivamente pelo organizador: " + nomeSala
            );

            // Se a sala ja teve sorteio, preserva o snapshot congelado marcando sala_excluida = true
            historicoService.marcarSalaExcluida(salaId);

            em.createQuery("DELETE FROM SorteioPar sp WHERE sp.sala.id = :salaId").setParameter("salaId", salaId).executeUpdate();
            em.createQuery("DELETE FROM LogLembrete ll WHERE ll.sala.id = :salaId").setParameter("salaId", salaId).executeUpdate();
            em.createQuery("DELETE FROM ConfiguracaoLembreteSala c WHERE c.sala.id = :salaId").setParameter("salaId", salaId).executeUpdate();
            em.createQuery("DELETE FROM ConviteEmail ce WHERE ce.sala.id = :salaId").setParameter("salaId", salaId).executeUpdate();
            em.createQuery("DELETE FROM ParticipacaoSala ps WHERE ps.sala.id = :salaId").setParameter("salaId", salaId).executeUpdate();
            em.flush();
            em.createQuery("DELETE FROM Sala s WHERE s.id = :salaId").setParameter("salaId", salaId).executeUpdate();
        });
    }

    @Override
    public Sala buscarAtivaOuFalhar(Long salaId) {
        return salaRepository.findAtivaById(salaId)
            .orElseThrow(() -> new ResourceNotFoundException("Sala nao encontrada."));
    }

    @Override
    public void validarAcessoSala(Long salaId, Usuario usuario, boolean isAdmin) {
        if (isAdmin) {
            return;
        }
        if (!participacaoSalaRepository.existsAtivaBySalaEUsuario(salaId, usuario.getId())) {
            throw new ForbiddenOperationException("Voce nao pertence a esta sala.");
        }
    }

    @Override
    @Transactional
    public Sala exigirAdminDaSala(Long salaId, Usuario usuario, boolean isGlobalAdmin) {
        Sala sala = buscarAtivaOuFalhar(salaId);
        if (!podeGerenciarSala(sala, usuario, isGlobalAdmin)) {
            throw new ForbiddenOperationException(
                "Apenas o organizador desta sala ou um administrador pode realizar esta acao."
            );
        }
        return sala;
    }

    @Override
    public boolean podeGerenciarSala(Sala sala, Usuario usuario, boolean isGlobalAdmin) {
        if (isGlobalAdmin) {
            return true;
        }
        if (sala.getCriadoPor() != null && sala.getCriadoPor().getId().equals(usuario.getId())) {
            return true;
        }
        return participacaoSalaRepository.isAdminDaSala(sala.getId(), usuario.getId());
    }

    private void aplicarDados(
        Sala sala,
        String nome,
        String descricao,
        Integer minimoParticipantes,
        String lembretesDiasAntes
    ) {
        sala.setNome(nome.trim());
        sala.setDescricao(descricao != null ? descricao.trim() : null);
        int minimo = minimoParticipantes != null ? minimoParticipantes : 3;
        if (minimo < 3) {
            throw new ValidationException("minimoParticipantes", "Minimo de participantes deve ser no minimo 3.");
        }
        sala.setMinimoParticipantes(minimo);
        String lembretes = (lembretesDiasAntes == null || lembretesDiasAntes.isBlank())
            ? "7,3,1"
            : lembretesDiasAntes.trim();
        sala.setLembretesDiasAntes(lembretes);
    }

    private String gerarCodigoUnico() {
        for (int i = 0; i < 10; i++) {
            String candidato = TokenHashUtil.gerarCodigoConvite();
            if (salaRepository.findByCodigoConvite(candidato).isEmpty()) {
                return candidato;
            }
        }
        throw new IllegalStateException("Nao foi possivel gerar codigo de convite unico.");
    }

    private SalaResponseDTO montarDto(Sala sala, Usuario usuario, boolean isGlobalAdmin) {
        long confirmados = participacaoSalaRepository.contarConfirmadosAtivosPorSala(sala.getId());
        long pendentes = participacaoSalaRepository.contarPendentesAtivosPorSala(sala.getId());
        Optional<ParticipacaoSala> participacaoOpt = participacaoSalaRepository
            .findAtivaBySalaEUsuario(sala.getId(), usuario.getId());

        Boolean usuarioConfirmado = participacaoOpt
            .map(ParticipacaoSala::isConfirmado)
            .orElse(Boolean.FALSE);

        boolean ehCriador = sala.getCriadoPor() != null && sala.getCriadoPor().getId().equals(usuario.getId());
        PapelSala meuPapel = (ehCriador || participacaoOpt.map(ps -> ps.getPapelSala() == PapelSala.ADMIN_SALA).orElse(false))
            ? PapelSala.ADMIN_SALA
            : (participacaoOpt.isPresent() ? PapelSala.PARTICIPANTE : null);
        boolean podeGerenciar = isGlobalAdmin || meuPapel == PapelSala.ADMIN_SALA;
        boolean podeExcluir = ehCriador && !sala.isModoTeste();

        return SalaResponseDTO.valueOf(
            sala,
            podeGerenciar,
            confirmados,
            pendentes,
            usuarioConfirmado,
            meuPapel,
            podeGerenciar,
            podeExcluir
        );
    }
}
