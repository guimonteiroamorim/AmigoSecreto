package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.SalaResponseDTO;
import br.unitins.amigosecreto.exception.ConflictException;
import br.unitins.amigosecreto.exception.ResourceNotFoundException;
import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.PapelSala;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusSala;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.ParticipacaoSalaRepository;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.TokenHashUtil;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ModoTesteServiceImpl implements ModoTesteService {

    private static final DateTimeFormatter FMT_TESTE = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private record ParticipanteFicticio(String nome, String desejos, String obs) {}

    private static final List<ParticipanteFicticio> FICTICIOS = List.of(
        new ParticipanteFicticio(
            "Ana (Teste)",
            "Livro de receitas caseiras, caneca térmica ou chocolate amargo.",
            "Gosta de cores neutras e café especial."
        ),
        new ParticipanteFicticio(
            "Carlos (Teste)",
            "Camiseta polo tamanho G, garrafa térmica ou fone de ouvido simples.",
            "Prefere tons de azul ou verde."
        ),
        new ParticipanteFicticio(
            "Marina (Teste)",
            "Vela aromática, nécessaire de viagem ou jogo de chá.",
            "Adora itens de casa e jardim."
        ),
        new ParticipanteFicticio(
            "João (Teste)",
            "Jogo de tabuleiro, boné ou kit churrasco.",
            "Calçado 41, camiseta M."
        )
    );

    @Inject
    SalaRepository salaRepository;

    @Inject
    ParticipacaoSalaRepository participacaoSalaRepository;

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    AuditoriaService auditoriaService;

    @Override
    @Transactional
    public Optional<SalaResponseDTO> buscarAtivaDoAdmin(Usuario admin) {
        List<Sala> salas = salaRepository.listarSalasTesteDoAdmin(admin.getId());
        if (salas.isEmpty()) {
            return Optional.empty();
        }
        Sala sala = salas.get(0);
        long confirmados = participacaoSalaRepository.contarConfirmadosAtivosPorSala(sala.getId());
        long pendentes = participacaoSalaRepository.contarPendentesAtivosPorSala(sala.getId());
        return Optional.of(SalaResponseDTO.valueOf(
            sala, true, confirmados, pendentes, Boolean.TRUE, PapelSala.ADMIN_SALA, true, false
        ));
    }

    @Override
    @Transactional
    public SalaResponseDTO iniciarModoTeste(Usuario admin) {
        // Limpa eventual sala de teste anterior do mesmo admin para nao acumular lixo
        List<Sala> anteriores = salaRepository.listarSalasTesteDoAdmin(admin.getId());
        for (Sala antiga : anteriores) {
            excluirSalaTesteInterno(antiga, admin);
        }

        Usuario adminRef = usuarioRepository.findById(admin.getId());
        OffsetDateTime agoraUtc = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime prazoUtc = agoraUtc.plusSeconds(60);
        String sufixoHora = agoraUtc.atZoneSameInstant(LembreteServiceImpl.FUSO_BRASIL).format(FMT_TESTE);

        Sala sala = new Sala();
        sala.setNome("Sala de Teste — " + sufixoHora);
        sala.setDescricao("Sala temporária em Modo de Teste com contas fictícias e sorteio automático em 1 minuto.");
        sala.setCodigoConvite(gerarCodigoUnico());
        sala.setPrazoConfirmacao(prazoUtc);
        sala.setStatus(StatusSala.ABERTA);
        sala.setMinimoParticipantes(3);
        sala.setLembretesDiasAntes("1");
        sala.setNumeroRodada(0);
        sala.setModoTeste(true);
        sala.setCriadoPor(adminRef);
        salaRepository.persist(sala);

        // Adiciona o admin como organizador confirmado
        ParticipacaoSala psAdmin = new ParticipacaoSala();
        psAdmin.setSala(sala);
        psAdmin.setUsuario(adminRef);
        psAdmin.setPapelSala(PapelSala.ADMIN_SALA);
        psAdmin.setConfirmado(Boolean.TRUE);
        psAdmin.setConfirmadoEm(agoraUtc);
        participacaoSalaRepository.persist(psAdmin);

        // Cria 4 contas ficticias isoladas (zero Keycloak, zero SMTP real)
        String lote = UUID.randomUUID().toString().substring(0, 8);
        int idx = 1;
        for (ParticipanteFicticio f : FICTICIOS) {
            Usuario fake = new Usuario();
            fake.setKeycloakId("test:" + lote + "-" + idx);
            fake.setNomeCompleto(f.nome());
            fake.setEmail("teste-" + lote + "-" + idx + "@modo-teste.invalid");
            fake.setPapel(PapelUsuario.PARTICIPANTE);
            fake.setContaTeste(true);
            fake.setPossuiSenhaLocal(false);
            usuarioRepository.persist(fake);

            Portfolio pf = new Portfolio();
            pf.setUsuario(fake);
            pf.setNomeExibicao(f.nome());
            pf.setDesejosPresente(f.desejos());
            pf.setObservacoesExtras(f.obs());
            portfolioRepository.persist(pf);

            ParticipacaoSala psFake = new ParticipacaoSala();
            psFake.setSala(sala);
            psFake.setUsuario(fake);
            psFake.setPapelSala(PapelSala.PARTICIPANTE);
            psFake.setConfirmado(Boolean.TRUE);
            psFake.setConfirmadoEm(agoraUtc);
            participacaoSalaRepository.persist(psFake);
            idx++;
        }

        auditoriaService.registrar(
            adminRef,
            sala,
            AcaoAuditoria.INICIAR_MODO_TESTE,
            "Modo de teste iniciado com 4 contas ficticias e prazo de 1 minuto."
        );

        long confirmados = 1L + FICTICIOS.size();
        return SalaResponseDTO.valueOf(
            sala, true, confirmados, 0L, Boolean.TRUE, PapelSala.ADMIN_SALA, true, false
        );
    }

    @Override
    @Transactional
    public void sairDoModoTeste(Long salaId, Usuario admin) {
        Sala sala = salaRepository.findAtivaByIdComLock(salaId)
            .orElseThrow(() -> new ResourceNotFoundException("Sala de teste nao encontrada."));
        if (!sala.isModoTeste()) {
            throw new ConflictException("Este endpoint permite encerrar apenas salas de Modo de Teste.");
        }
        Usuario adminRef = usuarioRepository.findById(admin.getId());
        excluirSalaTesteInterno(sala, adminRef);
    }

    private void excluirSalaTesteInterno(Sala sala, Usuario adminRef) {
        Long salaId = sala.getId();
        String nomeSala = sala.getNome();
        EntityManager em = salaRepository.getEntityManager();

        // Identifica contas ficticias exclusivas desta sala de teste
        List<Long> contasTesteIds = em.createQuery(
                """
                SELECT DISTINCT ps.usuario.id FROM ParticipacaoSala ps
                WHERE ps.sala.id = :salaId
                  AND ps.usuario.contaTeste = true
                """,
                Long.class
            )
            .setParameter("salaId", salaId)
            .getResultList();

        // Preserva auditoria_evento (sala_id = null + snapshot do nome)
        em.createQuery("UPDATE AuditoriaEvento ae SET ae.sala = null, ae.salaNomeSnapshot = COALESCE(ae.salaNomeSnapshot, :nome) WHERE ae.sala.id = :salaId")
            .setParameter("nome", nomeSala)
            .setParameter("salaId", salaId)
            .executeUpdate();

        auditoriaService.registrarSemSala(
            adminRef,
            nomeSala,
            AcaoAuditoria.SAIR_MODO_TESTE,
            "Modo de teste encerrado e limpo (" + contasTesteIds.size() + " contas ficticias removidas)."
        );

        // Remove todos os registros vinculados a sala de teste
        em.createQuery("DELETE FROM SorteioPar sp WHERE sp.sala.id = :salaId").setParameter("salaId", salaId).executeUpdate();
        em.createQuery("DELETE FROM LogLembrete ll WHERE ll.sala.id = :salaId").setParameter("salaId", salaId).executeUpdate();
        em.createQuery("DELETE FROM ConfiguracaoLembreteSala c WHERE c.sala.id = :salaId").setParameter("salaId", salaId).executeUpdate();
        em.createQuery("DELETE FROM ConviteEmail ce WHERE ce.sala.id = :salaId").setParameter("salaId", salaId).executeUpdate();
        em.createQuery("DELETE FROM ParticipacaoSala ps WHERE ps.sala.id = :salaId").setParameter("salaId", salaId).executeUpdate();
        em.flush();
        em.createQuery("DELETE FROM Sala s WHERE s.id = :salaId").setParameter("salaId", salaId).executeUpdate();

        // Remove as contas ficticias criadas para esta sala (se nao estiverem em outra sala)
        if (!contasTesteIds.isEmpty()) {
            em.createQuery("UPDATE AuditoriaEvento ae SET ae.usuario = null WHERE ae.usuario.id IN :ids")
                .setParameter("ids", contasTesteIds)
                .executeUpdate();
            em.createQuery("DELETE FROM TokenAcaoConta t WHERE t.usuario.id IN :ids")
                .setParameter("ids", contasTesteIds)
                .executeUpdate();
            em.createQuery("DELETE FROM Portfolio p WHERE p.usuario.id IN :ids")
                .setParameter("ids", contasTesteIds)
                .executeUpdate();
            em.createQuery("DELETE FROM ParticipacaoSala ps WHERE ps.usuario.id IN :ids")
                .setParameter("ids", contasTesteIds)
                .executeUpdate();
            em.createQuery("DELETE FROM Usuario u WHERE u.id IN :ids AND u.contaTeste = true")
                .setParameter("ids", contasTesteIds)
                .executeUpdate();
        }
        em.flush();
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
}
