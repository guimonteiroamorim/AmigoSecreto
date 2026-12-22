package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.HistoricoSalaResponseDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.exception.ForbiddenOperationException;
import br.unitins.amigosecreto.exception.ResourceNotFoundException;
import br.unitins.amigosecreto.model.HistoricoSala;
import br.unitins.amigosecreto.model.HistoricoSalaParticipante;
import br.unitins.amigosecreto.model.PapelSala;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.SorteioPar;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.HistoricoSalaParticipanteRepository;
import br.unitins.amigosecreto.repository.HistoricoSalaRepository;
import br.unitins.amigosecreto.repository.ParticipacaoSalaRepository;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class HistoricoServiceImpl implements HistoricoService {

    @Inject
    HistoricoSalaRepository historicoSalaRepository;

    @Inject
    HistoricoSalaParticipanteRepository historicoParticipanteRepository;

    @Inject
    ParticipacaoSalaRepository participacaoSalaRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    ArmazenamentoFotoService armazenamentoFotoService;

    @Override
    @Transactional
    public void registrarSnapshotSorteio(Sala sala, int rodada, OffsetDateTime dataSorteio, List<SorteioPar> pares) {
        // Regra absoluta: Modo de Teste NUNCA suja o historico
        if (sala == null || sala.isModoTeste() || pares == null || pares.isEmpty()) {
            return;
        }

        // Marca eventual rodada anterior da mesma sala como substituida
        historicoSalaRepository.marcarSubstituidasPorSalaOrigem(sala.getId());

        HistoricoSala hs = new HistoricoSala();
        hs.setSalaOrigemId(sala.getId());
        hs.setNomeSala(sala.getNome());
        hs.setDescricaoValor(sala.getDescricao());
        Usuario organizador = sala.getCriadoPor();
        hs.setOrganizadorUsuarioId(organizador != null ? organizador.getId() : null);
        hs.setOrganizadorNomeSnapshot(organizador != null ? organizador.getNomeCompleto() : "Organizador da sala");
        hs.setRodada(rodada);
        hs.setDataPrazoSorteio(sala.getPrazoConfirmacao());
        hs.setDataSorteio(dataSorteio != null ? dataSorteio : OffsetDateTime.now(ZoneOffset.UTC));
        hs.setTotalParticipantes(pares.size());
        hs.setSubstituida(false);
        hs.setSalaExcluida(false);
        historicoSalaRepository.persist(hs);

        Map<Long, PapelSala> papeisPorUsuario = new HashMap<>();
        for (ParticipacaoSala ps : participacaoSalaRepository.listarAtivasPorSala(sala.getId())) {
            if (ps.getUsuario() != null) {
                papeisPorUsuario.put(ps.getUsuario().getId(), ps.getPapelSala());
            }
        }

        for (SorteioPar par : pares) {
            Usuario sorteador = par.getSorteador();
            Usuario sorteado = par.getSorteado();
            Portfolio pSorteador = portfolioRepository.findByUsuarioId(sorteador.getId()).orElse(null);
            Portfolio pSorteado = portfolioRepository.findByUsuarioId(sorteado.getId()).orElse(null);

            boolean ehOrganizador =
                (organizador != null && organizador.getId().equals(sorteador.getId()))
                    || papeisPorUsuario.get(sorteador.getId()) == PapelSala.ADMIN_SALA;

            HistoricoSalaParticipante item = new HistoricoSalaParticipante();
            item.setHistoricoSala(hs);
            item.setUsuarioId(sorteador.getId());
            item.setNomeSnapshot(
                pSorteador != null && pSorteador.getNomeExibicao() != null && !pSorteador.getNomeExibicao().isBlank()
                    ? pSorteador.getNomeExibicao()
                    : sorteador.getNomeCompleto()
            );
            item.setPapelSalaSnapshot(ehOrganizador ? "ORGANIZADOR" : "PARTICIPANTE");

            item.setAmigoUsuarioId(sorteado.getId());
            item.setAmigoNomeSnapshot(sorteado.getNomeCompleto());
            item.setAmigoNomeExibicaoSnapshot(
                pSorteado != null && pSorteado.getNomeExibicao() != null && !pSorteado.getNomeExibicao().isBlank()
                    ? pSorteado.getNomeExibicao()
                    : sorteado.getNomeCompleto()
            );
            item.setAmigoDicasSnapshot(pSorteado != null ? pSorteado.getDesejosPresente() : null);
            item.setAmigoObservacoesSnapshot(pSorteado != null ? pSorteado.getObservacoesExtras() : null);

            historicoParticipanteRepository.persist(item);
        }
    }

    @Override
    @Transactional
    public void marcarSalaExcluida(Long salaId) {
        if (salaId == null) {
            return;
        }
        historicoSalaRepository.marcarSalaExcluida(salaId, OffsetDateTime.now(ZoneOffset.UTC));
    }

    @Override
    @Transactional
    public PageResponse<HistoricoSalaResponseDTO> listarMeuHistorico(
        Usuario usuario,
        boolean incluirSubstituidas,
        int page,
        int pageSize
    ) {
        int safePage = PageResponse.sanitizePage(page);
        int safeSize = PageResponse.sanitizePageSize(pageSize);

        List<HistoricoSala> registros = historicoSalaRepository.listarDoUsuarioPaginado(
            usuario.getId(),
            incluirSubstituidas,
            safePage,
            safeSize
        );
        long total = historicoSalaRepository.contarDoUsuario(usuario.getId(), incluirSubstituidas);

        List<HistoricoSalaResponseDTO> items = registros.stream()
            .map(h -> montarDtoParaUsuario(h, usuario.getId()))
            .toList();

        return PageResponse.of(items, safePage, safeSize, total);
    }

    @Override
    @Transactional
    public ArmazenamentoFotoService.ConteudoFoto baixarFotoMeuAmigo(Long historicoId, Usuario usuario) {
        HistoricoSala hs = historicoSalaRepository.findById(historicoId);
        if (hs == null) {
            throw new ResourceNotFoundException("Registro de historico nao encontrado.");
        }

        HistoricoSalaParticipante minhaParticipacao = historicoParticipanteRepository
            .findPorHistoricoEUsuario(historicoId, usuario.getId())
            .orElseThrow(() -> new ForbiddenOperationException("Voce nao participou desta sala."));

        Long amigoId = minhaParticipacao.getAmigoUsuarioId();
        if (amigoId == null) {
            throw new ResourceNotFoundException("Foto nao disponivel para este amigo secreto.");
        }

        Portfolio portfolioAmigo = portfolioRepository.findByUsuarioId(amigoId)
            .orElseThrow(() -> new ResourceNotFoundException("Foto nao disponivel para este amigo secreto."));
        if (!portfolioAmigo.possuiFoto()) {
            throw new ResourceNotFoundException("Foto nao disponivel para este amigo secreto.");
        }

        return armazenamentoFotoService.baixarFoto(
            portfolioAmigo.getFotoObjectKey(),
            portfolioAmigo.getFotoContentType()
        );
    }

    private HistoricoSalaResponseDTO montarDtoParaUsuario(HistoricoSala hs, Long usuarioId) {
        List<HistoricoSalaParticipante> todos = historicoParticipanteRepository.listarPorHistoricoSala(hs.getId());

        // Lista publica da sala congelada: apenas nome e papel (ZERO e-mail, ZERO telefone, ZERO pares)
        List<HistoricoSalaResponseDTO.ParticipanteSnapshotDTO> participantesDto = todos.stream()
            .map(p -> new HistoricoSalaResponseDTO.ParticipanteSnapshotDTO(
                p.getNomeSnapshot(),
                p.getPapelSalaSnapshot()
            ))
            .toList();

        // Somente o par do proprio usuario logado
        HistoricoSalaParticipante meuRegistro = todos.stream()
            .filter(p -> usuarioId.equals(p.getUsuarioId()))
            .findFirst()
            .orElse(null);

        HistoricoSalaResponseDTO.MeuAmigoSnapshotDTO meuAmigoDto = null;
        if (meuRegistro != null) {
            Long amigoId = meuRegistro.getAmigoUsuarioId();
            boolean fotoDisponivel = false;
            if (amigoId != null) {
                fotoDisponivel = portfolioRepository.findByUsuarioId(amigoId)
                    .map(Portfolio::possuiFoto)
                    .orElse(false);
            }
            String fotoUrl = fotoDisponivel ? "/api/historico/" + hs.getId() + "/meu-amigo/foto" : null;
            meuAmigoDto = new HistoricoSalaResponseDTO.MeuAmigoSnapshotDTO(
                amigoId,
                meuRegistro.getAmigoNomeSnapshot(),
                meuRegistro.getAmigoNomeExibicaoSnapshot() != null
                    ? meuRegistro.getAmigoNomeExibicaoSnapshot()
                    : meuRegistro.getAmigoNomeSnapshot(),
                meuRegistro.getAmigoDicasSnapshot(),
                meuRegistro.getAmigoObservacoesSnapshot(),
                fotoDisponivel,
                fotoUrl
            );
        }

        return new HistoricoSalaResponseDTO(
            hs.getId(),
            hs.getSalaOrigemId(),
            hs.getNomeSala(),
            hs.getDescricaoValor(),
            hs.getOrganizadorNomeSnapshot(),
            hs.getRodada(),
            hs.getDataPrazoSorteio(),
            hs.getDataSorteio(),
            hs.getTotalParticipantes(),
            hs.isSubstituida(),
            hs.isSalaExcluida(),
            hs.getSalaExcluidaEm(),
            participantesDto,
            meuAmigoDto
        );
    }
}
