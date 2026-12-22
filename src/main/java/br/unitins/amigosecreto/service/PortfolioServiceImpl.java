package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.FamiliaPerfilResponseDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.dto.PortfolioRequestDTO;
import br.unitins.amigosecreto.dto.PortfolioResponseDTO;
import br.unitins.amigosecreto.exception.ForbiddenOperationException;
import br.unitins.amigosecreto.exception.ResourceNotFoundException;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.ParticipacaoSalaRepository;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;

@ApplicationScoped
public class PortfolioServiceImpl implements PortfolioService {

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    ParticipacaoSalaRepository participacaoSalaRepository;

    @Inject
    SalaService salaService;

    @Inject
    ArmazenamentoFotoService armazenamentoFotoService;

    @Override
    @Transactional
    public PortfolioResponseDTO buscarMeu(Usuario usuario) {
        Portfolio portfolio = buscarOuCriarPortfolio(usuario);
        return PortfolioResponseDTO.valueOfMeu(portfolio);
    }

    @Override
    @Transactional
    public PortfolioResponseDTO atualizarMeu(PortfolioRequestDTO dto, Usuario usuario) {
        Portfolio portfolio = buscarOuCriarPortfolio(usuario);
        aplicarDados(portfolio, dto);
        return PortfolioResponseDTO.valueOfMeu(portfolio);
    }

    @Override
    public PortfolioResponseDTO atualizarFoto(Usuario usuario, byte[] conteudo, String contentTypeDeclarado) {
        // 1. Upload seguro para RustFS primeiro (valida tamanho e magic bytes antes de tocar no banco)
        ArmazenamentoFotoService.ResultadoUploadFoto upload =
            armazenamentoFotoService.uploadFoto(conteudo, contentTypeDeclarado);

        record ResultadoAtualizacao(PortfolioResponseDTO dto, String chaveAntiga) {}

        ResultadoAtualizacao resultado;
        try {
            resultado = QuarkusTransaction.requiringNew().call(() -> {
                Portfolio portfolio = buscarOuCriarPortfolio(usuario);
                String antiga = portfolio.getFotoObjectKey();
                portfolio.setFotoObjectKey(upload.objectKey());
                portfolio.setFotoContentType(upload.contentType());
                return new ResultadoAtualizacao(PortfolioResponseDTO.valueOfMeu(portfolio), antiga);
            });
        } catch (RuntimeException ex) {
            // Se falhou ao atualizar no banco, remove o objeto recem-subido no S3
            armazenamentoFotoService.excluirFoto(upload.objectKey());
            throw ex;
        }

        // 2. Remove foto antiga em best-effort apos commit bem-sucedido
        if (resultado.chaveAntiga() != null && !resultado.chaveAntiga().isBlank()) {
            armazenamentoFotoService.excluirFoto(resultado.chaveAntiga());
        }
        return resultado.dto();
    }

    @Override
    public void removerFoto(Usuario usuario) {
        String chaveAntiga = QuarkusTransaction.requiringNew().call(() -> {
            Portfolio portfolio = buscarOuCriarPortfolio(usuario);
            String antiga = portfolio.getFotoObjectKey();
            portfolio.setFotoObjectKey(null);
            portfolio.setFotoContentType(null);
            return antiga;
        });

        if (chaveAntiga != null && !chaveAntiga.isBlank()) {
            armazenamentoFotoService.excluirFoto(chaveAntiga);
        }
    }

    @Override
    @Transactional
    public ArmazenamentoFotoService.ConteudoFoto baixarMinhaFoto(Usuario usuario) {
        Portfolio portfolio = portfolioRepository.findByUsuarioId(usuario.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Portfolio nao encontrado."));
        if (!portfolio.possuiFoto()) {
            throw new ResourceNotFoundException("Voce ainda nao cadastrou foto no portfolio.");
        }
        return armazenamentoFotoService.baixarFoto(portfolio.getFotoObjectKey(), portfolio.getFotoContentType());
    }

    @Override
    @Transactional
    public PageResponse<PortfolioResponseDTO> listarDaSala(
        Long salaId,
        String busca,
        Usuario solicitante,
        boolean isAdmin,
        int page,
        int pageSize
    ) {
        salaService.buscarAtivaOuFalhar(salaId);
        salaService.validarAcessoSala(salaId, solicitante, isAdmin);

        int safePage = PageResponse.sanitizePage(page);
        int safeSize = PageResponse.sanitizePageSize(pageSize);

        List<PortfolioResponseDTO> items = portfolioRepository
            .listarDaSalaPaginado(salaId, busca, safePage, safeSize)
            .stream()
            .map(p -> PortfolioResponseDTO.valueOf(p, salaId))
            .toList();
        long total = portfolioRepository.contarDaSala(salaId, busca);
        return PageResponse.of(items, safePage, safeSize, total);
    }

    @Override
    @Transactional
    public PortfolioResponseDTO buscarDaSala(Long salaId, Long usuarioId, Usuario solicitante, boolean isAdmin) {
        salaService.buscarAtivaOuFalhar(salaId);
        salaService.validarAcessoSala(salaId, solicitante, isAdmin);

        if (!participacaoSalaRepository.existsAtivaBySalaEUsuario(salaId, usuarioId)) {
            throw new ResourceNotFoundException("Participante nao encontrado nesta sala.");
        }

        Portfolio portfolio = portfolioRepository.findByUsuarioId(usuarioId)
            .orElseThrow(() -> new ResourceNotFoundException("Portfolio nao encontrado."));
        return PortfolioResponseDTO.valueOf(portfolio, salaId);
    }

    @Override
    @Transactional
    public ArmazenamentoFotoService.ConteudoFoto baixarFotoDaSala(
        Long salaId,
        Long usuarioId,
        Usuario solicitante,
        boolean isAdmin
    ) {
        salaService.buscarAtivaOuFalhar(salaId);
        salaService.validarAcessoSala(salaId, solicitante, isAdmin);

        if (!participacaoSalaRepository.existsAtivaBySalaEUsuario(salaId, usuarioId)) {
            throw new ResourceNotFoundException("Participante nao encontrado nesta sala.");
        }

        Portfolio portfolio = portfolioRepository.findByUsuarioId(usuarioId)
            .orElseThrow(() -> new ResourceNotFoundException("Portfolio nao encontrado."));
        if (!portfolio.possuiFoto()) {
            throw new ResourceNotFoundException("Este participante nao possui foto cadastrada.");
        }

        return armazenamentoFotoService.baixarFoto(portfolio.getFotoObjectKey(), portfolio.getFotoContentType());
    }

    @Override
    @Transactional
    public PageResponse<FamiliaPerfilResponseDTO> listarFamilia(
        Long salaId,
        String busca,
        Usuario solicitante,
        boolean isAdmin,
        int page,
        int pageSize
    ) {
        int safePage = PageResponse.sanitizePage(page);
        int safeSize = PageResponse.sanitizePageSize(pageSize);

        if (salaId != null) {
            var sala = salaService.buscarAtivaOuFalhar(salaId);
            salaService.validarAcessoSala(salaId, solicitante, isAdmin);
            List<Portfolio> list = portfolioRepository.listarDaSalaPaginado(salaId, busca, safePage, safeSize);
            long total = portfolioRepository.contarDaSala(salaId, busca);
            var organizadores = new java.util.HashSet<>(participacaoSalaRepository.listarOrganizadorIdsDaSala(salaId));
            if (sala.getCriadoPor() != null) {
                organizadores.add(sala.getCriadoPor().getId());
            }
            List<FamiliaPerfilResponseDTO> items = list.stream()
                .map(p -> {
                    List<String> organiza = organizadores.contains(p.getUsuario().getId())
                        ? List.of(sala.getNome())
                        : List.of();
                    return FamiliaPerfilResponseDTO.valueOf(p, List.of(sala.getNome()), organiza);
                })
                .toList();
            return PageResponse.of(items, safePage, safeSize, total);
        }

        List<Portfolio> list = portfolioRepository.listarFamiliaDoUsuarioPaginado(
            solicitante.getId(), busca, safePage, safeSize
        );
        long total = portfolioRepository.contarFamiliaDoUsuario(solicitante.getId(), busca);
        List<FamiliaPerfilResponseDTO> items = list.stream()
            .map(p -> {
                Long alvoId = p.getUsuario().getId();
                List<String> comuns = participacaoSalaRepository.listarNomesSalasEmComum(
                    solicitante.getId(), alvoId
                );
                List<String> organiza = participacaoSalaRepository.listarNomesSalasEmComumOrganizadasPor(
                    solicitante.getId(), alvoId
                );
                return FamiliaPerfilResponseDTO.valueOf(p, comuns, organiza);
            })
            .toList();
        return PageResponse.of(items, safePage, safeSize, total);
    }

    @Override
    @Transactional
    public FamiliaPerfilResponseDTO buscarPerfilFamiliar(Long usuarioId, Usuario solicitante, boolean isAdmin) {
        exigirAcessoFamiliar(usuarioId, solicitante, isAdmin);
        Portfolio portfolio = portfolioRepository.findByUsuarioId(usuarioId)
            .orElseThrow(() -> new ResourceNotFoundException("Perfil nao encontrado."));
        List<String> comuns = participacaoSalaRepository.listarNomesSalasEmComum(solicitante.getId(), usuarioId);
        List<String> organiza = participacaoSalaRepository.listarNomesSalasEmComumOrganizadasPor(solicitante.getId(), usuarioId);
        return FamiliaPerfilResponseDTO.valueOf(portfolio, comuns, organiza);
    }

    @Override
    @Transactional
    public ArmazenamentoFotoService.ConteudoFoto baixarFotoFamiliar(Long usuarioId, Usuario solicitante, boolean isAdmin) {
        exigirAcessoFamiliar(usuarioId, solicitante, isAdmin);
        Portfolio portfolio = portfolioRepository.findByUsuarioId(usuarioId)
            .orElseThrow(() -> new ResourceNotFoundException("Perfil nao encontrado."));
        if (!portfolio.possuiFoto()) {
            throw new ResourceNotFoundException("Este participante nao possui foto cadastrada.");
        }
        return armazenamentoFotoService.baixarFoto(portfolio.getFotoObjectKey(), portfolio.getFotoContentType());
    }

    private void exigirAcessoFamiliar(Long alvoUsuarioId, Usuario solicitante, boolean isAdmin) {
        if (isAdmin || solicitante.getId().equals(alvoUsuarioId)) {
            return;
        }
        if (!participacaoSalaRepository.compartilhamSalaAtiva(solicitante.getId(), alvoUsuarioId)) {
            throw new ForbiddenOperationException("Voce nao compartilha nenhuma sala ativa com este participante.");
        }
    }

    private Portfolio buscarOuCriarPortfolio(Usuario usuario) {
        return portfolioRepository.findByUsuarioId(usuario.getId()).orElseGet(() -> {
            Portfolio novo = new Portfolio();
            novo.setUsuario(usuario);
            String nome = usuario.getNomeCompleto() != null ? usuario.getNomeCompleto().trim() : "Familiar";
            novo.setNomeExibicao(nome.length() > 80 ? nome.substring(0, 80) : nome);
            portfolioRepository.persist(novo);
            return novo;
        });
    }

    private void aplicarDados(Portfolio portfolio, PortfolioRequestDTO dto) {
        portfolio.setNomeExibicao(dto.nomeExibicao().trim());
        portfolio.setDesejosPresente(dto.desejosPresente() != null ? dto.desejosPresente().trim() : null);
        portfolio.setObservacoesExtras(dto.observacoesExtras() != null ? dto.observacoesExtras().trim() : null);
    }
}
