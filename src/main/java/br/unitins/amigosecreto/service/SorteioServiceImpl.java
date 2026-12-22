package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.ExecutarSorteioRequestDTO;
import br.unitins.amigosecreto.dto.MeuSorteioResponseDTO;
import br.unitins.amigosecreto.dto.RefazerSorteioRequestDTO;
import br.unitins.amigosecreto.dto.SorteioAdminParResponseDTO;
import br.unitins.amigosecreto.dto.SorteioAdminTodosResponseDTO;
import br.unitins.amigosecreto.exception.ConflictException;
import br.unitins.amigosecreto.exception.ForbiddenOperationException;
import br.unitins.amigosecreto.exception.ResourceNotFoundException;
import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.SorteioPar;
import br.unitins.amigosecreto.model.StatusSala;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.ParticipacaoSalaRepository;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.repository.SorteioParRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@ApplicationScoped
public class SorteioServiceImpl implements SorteioService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Inject
    SalaRepository salaRepository;

    @Inject
    ParticipacaoSalaRepository participacaoSalaRepository;

    @Inject
    SorteioParRepository sorteioParRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    AuditoriaService auditoriaService;

    @Inject
    HistoricoService historicoService;

    @Inject
    Event<SorteioConcluidoEvent> sorteioConcluidoEvent;

    public record ParGerado(Usuario sorteador, Usuario sorteado) {}

    /**
     * Algoritmo de sorteio O(n) em ciclo unico com Fisher-Yates + SecureRandom.
     * Garantias matematicas para N >= 3:
     * - Zero autotiro (i != (i + 1) % N)
     * - Bijecao exata (cada participante tira exatamente 1 e e tirado por exatamente 1)
     * - Ausencia de duplas mutuas triviais (A <-> B)
     * - Zero risco de loop infinito
     */
    public static List<ParGerado> gerarParesCicloUnico(List<Usuario> participantes, SecureRandom random) {
        if (participantes == null || participantes.size() < 3) {
            throw new ConflictException("Sao necessarios no minimo 3 participantes confirmados para realizar o sorteio.");
        }
        List<Usuario> embaralhados = new ArrayList<>(participantes);
        SecureRandom rng = random != null ? random : SECURE_RANDOM;
        for (int i = embaralhados.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            Usuario tmp = embaralhados.get(i);
            embaralhados.set(i, embaralhados.get(j));
            embaralhados.set(j, tmp);
        }

        int n = embaralhados.size();
        List<ParGerado> pares = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            Usuario sorteador = embaralhados.get(i);
            Usuario sorteado = embaralhados.get((i + 1) % n);
            pares.add(new ParGerado(sorteador, sorteado));
        }
        return pares;
    }

    @Override
    @Transactional
    public StatusExecucaoAgendada executarSeVencido(Long salaId) {
        Sala sala = salaRepository.findAtivaByIdComLock(salaId).orElse(null);
        if (sala == null || sala.getStatus() != StatusSala.ABERTA) {
            return new StatusExecucaoAgendada(ResultadoExecucaoAgendada.JA_PROCESSADO, 0);
        }

        OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);
        if (agora.isBefore(sala.getPrazoConfirmacao())) {
            return new StatusExecucaoAgendada(ResultadoExecucaoAgendada.JA_PROCESSADO, 0);
        }

        List<Usuario> confirmados = buscarConfirmados(salaId);
        int minimo = Math.max(3, sala.getMinimoParticipantes());
        if (confirmados.size() < minimo) {
            return new StatusExecucaoAgendada(ResultadoExecucaoAgendada.MINIMO_NAO_ATINGIDO, confirmados.size());
        }

        executarEGerarPares(sala, confirmados, false);
        return new StatusExecucaoAgendada(ResultadoExecucaoAgendada.EXECUTADO, confirmados.size());
    }

    @Override
    @Transactional
    public SorteioAdminTodosResponseDTO executarManual(Long salaId, ExecutarSorteioRequestDTO dto, Usuario admin) {
        Sala sala = salaRepository.findAtivaByIdComLock(salaId)
            .orElseThrow(() -> new ResourceNotFoundException("Sala nao encontrada."));

        if (sala.getStatus() != StatusSala.ABERTA) {
            throw new ConflictException(
                "Esta sala nao esta ABERTA (status atual: " + sala.getStatus()
                    + "). Para gerar um novo sorteio utilize o endpoint de refazer sorteio."
            );
        }

        List<Usuario> confirmados = buscarConfirmados(salaId);
        int minimo = Math.max(3, sala.getMinimoParticipantes());
        if (confirmados.size() < minimo) {
            throw new ConflictException(
                "Participantes confirmados insuficientes (" + confirmados.size() + " de " + minimo + " necessarios)."
            );
        }

        List<SorteioPar> pares = executarEGerarPares(sala, confirmados, false);
        auditoriaService.registrar(
            admin,
            sala,
            AcaoAuditoria.EXECUTAR_SORTEIO_MANUAL,
            "Sorteio manual executado na rodada " + sala.getNumeroRodada() + " com " + confirmados.size() + " participantes."
        );

        return montarRespostaAdmin(sala, sala.getNumeroRodada(), pares);
    }

    @Override
    @Transactional
    public SorteioAdminTodosResponseDTO refazer(Long salaId, RefazerSorteioRequestDTO dto, Usuario admin) {
        Sala sala = salaRepository.findAtivaByIdComLock(salaId)
            .orElseThrow(() -> new ResourceNotFoundException("Sala nao encontrada."));

        if (sala.getStatus() == StatusSala.ENCERRADA || sala.getStatus() == StatusSala.CANCELADA) {
            throw new ConflictException("Nao e possivel refazer sorteio em uma sala " + sala.getStatus() + ".");
        }

        List<Usuario> confirmados = buscarConfirmados(salaId);
        int minimo = Math.max(3, sala.getMinimoParticipantes());
        if (confirmados.size() < minimo) {
            throw new ConflictException(
                "Participantes confirmados insuficientes para refazer o sorteio ("
                    + confirmados.size() + " de " + minimo + " necessarios)."
            );
        }

        // 1. Desativa rodada anterior e executa flush() para liberar os indices unicos parciais WHERE ativo = true
        sorteioParRepository.desativarAtivosPorSala(salaId);

        // 2. Incrementa rodada, gera nova bijecao e dispara evento pos-commit (AFTER_SUCCESS)
        List<SorteioPar> novosPares = executarEGerarPares(sala, confirmados, true);

        // 3. Registra auditoria com motivo e numero da nova rodada (sem gravar nomes sorteados)
        auditoriaService.registrar(
            admin,
            sala,
            AcaoAuditoria.REFAZER_SORTEIO,
            "Rodada " + sala.getNumeroRodada() + " - Motivo: " + dto.motivo().trim()
        );

        return montarRespostaAdmin(sala, sala.getNumeroRodada(), novosPares);
    }

    @Override
    @Transactional
    public MeuSorteioResponseDTO consultarMeuSorteio(Long salaId, Usuario usuario) {
        Sala sala = salaRepository.findAtivaById(salaId)
            .orElseThrow(() -> new ResourceNotFoundException("Sala nao encontrada."));

        if (!participacaoSalaRepository.existsAtivaBySalaEUsuario(salaId, usuario.getId())) {
            throw new ForbiddenOperationException("Voce nao pertence a esta sala.");
        }

        if (sala.getStatus() != StatusSala.SORTEADA) {
            throw new ConflictException("O sorteio desta sala ainda nao foi realizado.");
        }

        SorteioPar meuPar = sorteioParRepository.findAtivoPorSalaESorteador(salaId, usuario.getId())
            .orElseThrow(() -> new ConflictException(
                "Voce nao participou do sorteio atual desta sala (confirmacao nao realizada antes do sorteio)."
            ));

        Portfolio portfolioSorteado = portfolioRepository.findByUsuarioId(meuPar.getSorteado().getId()).orElse(null);
        return MeuSorteioResponseDTO.valueOf(sala, meuPar, portfolioSorteado);
    }

    @Override
    @Transactional
    public MeuSorteioResponseDTO revelarMeuSorteio(Long salaId, Usuario usuario) {
        Sala sala = salaRepository.findAtivaById(salaId)
            .orElseThrow(() -> new ResourceNotFoundException("Sala nao encontrada."));

        if (!participacaoSalaRepository.existsAtivaBySalaEUsuario(salaId, usuario.getId())) {
            throw new ForbiddenOperationException("Voce nao pertence a esta sala.");
        }

        if (sala.getStatus() != StatusSala.SORTEADA) {
            throw new ConflictException("O sorteio desta sala ainda nao foi realizado.");
        }

        SorteioPar meuPar = sorteioParRepository.findAtivoPorSalaESorteador(salaId, usuario.getId())
            .orElseThrow(() -> new ConflictException(
                "Voce nao participou do sorteio atual desta sala (confirmacao nao realizada antes do sorteio)."
            ));

        // Idempotente: grava primeira_revelacao_em apenas na 1a vez (precisao de microssegundos compativel com PostgreSQL)
        if (meuPar.getPrimeiraRevelacaoEm() == null) {
            meuPar.setPrimeiraRevelacaoEm(OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
        }

        Portfolio portfolioSorteado = portfolioRepository.findByUsuarioId(meuPar.getSorteado().getId()).orElse(null);
        return MeuSorteioResponseDTO.valueOf(sala, meuPar, portfolioSorteado);
    }

    @Override
    @Transactional
    public SorteioAdminTodosResponseDTO consultarTodosAdmin(Long salaId, Integer rodada, Usuario admin) {
        Sala sala = salaRepository.findAtivaById(salaId)
            .orElseThrow(() -> new ResourceNotFoundException("Sala nao encontrada."));

        if (sala.getNumeroRodada() == null || sala.getNumeroRodada() < 1) {
            throw new ConflictException("Nenhum sorteio foi realizado ainda nesta sala.");
        }

        int rodadaAlvo = rodada != null ? rodada : sala.getNumeroRodada();
        List<SorteioPar> pares = rodada != null
            ? sorteioParRepository.listarPorSalaERodada(salaId, rodadaAlvo)
            : sorteioParRepository.listarAtivosPorSala(salaId);

        if (pares.isEmpty()) {
            throw new ResourceNotFoundException("Nenhum sorteio encontrado para a rodada " + rodadaAlvo + ".");
        }

        auditoriaService.registrar(
            admin,
            sala,
            AcaoAuditoria.CONSULTAR_TODOS_SORTEIOS,
            "Consulta administrativa de todos os sorteios da rodada " + rodadaAlvo + "."
        );

        return montarRespostaAdmin(sala, rodadaAlvo, pares);
    }

    private List<SorteioPar> executarEGerarPares(Sala sala, List<Usuario> confirmados, boolean refeito) {
        int novaRodada = (sala.getNumeroRodada() == null ? 0 : sala.getNumeroRodada()) + 1;
        OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);

        List<ParGerado> gerados = gerarParesCicloUnico(confirmados, SECURE_RANDOM);
        List<SorteioPar> entidades = new ArrayList<>(gerados.size());
        for (ParGerado par : gerados) {
            SorteioPar sp = new SorteioPar();
            sp.setSala(sala);
            sp.setRodada(novaRodada);
            sp.setSorteador(par.sorteador());
            sp.setSorteado(par.sorteado());
            sorteioParRepository.persist(sp);
            entidades.add(sp);
        }

        sala.setNumeroRodada(novaRodada);
        sala.setStatus(StatusSala.SORTEADA);
        sala.setSorteadoEm(agora);

        // Grava snapshot congelado no historico dentro da mesma transacao (ignora salas modo_teste)
        historicoService.registrarSnapshotSorteio(sala, novaRodada, agora, entidades);

        // Contas ficticias do Modo de Teste nunca disparam e-mail SMTP real
        List<SorteioConcluidoEvent.DestinatarioSorteio> destinatarios = confirmados.stream()
            .filter(u -> !u.isContaTeste() && (u.getEmail() == null || !u.getEmail().endsWith(".invalid")))
            .map(u -> new SorteioConcluidoEvent.DestinatarioSorteio(u.getEmail(), u.getNomeCompleto()))
            .toList();

        // Evento CDI processado SOMENTE em TransactionPhase.AFTER_SUCCESS (fora da transacao DB)
        if (!destinatarios.isEmpty()) {
            sorteioConcluidoEvent.fire(new SorteioConcluidoEvent(
                sala.getId(),
                sala.getNome(),
                novaRodada,
                refeito,
                destinatarios
            ));
        }

        return entidades;
    }

    private List<Usuario> buscarConfirmados(Long salaId) {
        return participacaoSalaRepository.listarConfirmadosAtivosPorSala(salaId)
            .stream()
            .map(ParticipacaoSala::getUsuario)
            .toList();
    }

    private SorteioAdminTodosResponseDTO montarRespostaAdmin(Sala sala, int rodada, List<SorteioPar> pares) {
        List<SorteioAdminParResponseDTO> dtos = pares.stream()
            .map(SorteioAdminParResponseDTO::valueOf)
            .toList();
        return new SorteioAdminTodosResponseDTO(
            sala.getId(),
            sala.getNome(),
            rodada,
            sala.getSorteadoEm(),
            dtos
        );
    }
}
