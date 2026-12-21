package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.ConviteResponseDTO;
import br.unitins.amigosecreto.dto.ParticipacaoResponseDTO;
import br.unitins.amigosecreto.dto.ParticipanteAdminItemDTO;
import br.unitins.amigosecreto.dto.ResumoParticipacaoAdminResponseDTO;
import br.unitins.amigosecreto.exception.ConflictException;
import br.unitins.amigosecreto.exception.ForbiddenOperationException;
import br.unitins.amigosecreto.exception.ResourceNotFoundException;
import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.ConviteEmail;
import br.unitins.amigosecreto.model.PapelSala;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusConvite;
import br.unitins.amigosecreto.model.StatusSala;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.ConviteEmailRepository;
import br.unitins.amigosecreto.repository.ParticipacaoSalaRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

@ApplicationScoped
public class ParticipacaoServiceImpl implements ParticipacaoService {

    private static final DateTimeFormatter FORMATO_PRAZO = DateTimeFormatter.ofPattern("dd/MM/yyyy 'as' HH:mm");

    @Inject
    SalaService salaService;

    @Inject
    ParticipacaoSalaRepository participacaoSalaRepository;

    @Inject
    ConviteEmailRepository conviteEmailRepository;

    @Inject
    AuditoriaService auditoriaService;

    @Override
    @Transactional
    public ParticipacaoResponseDTO confirmar(Long salaId, Usuario usuario) {
        Sala sala = salaService.buscarAtivaOuFalhar(salaId);
        validarJanelaConfirmacao(sala);

        ParticipacaoSala ps = participacaoSalaRepository.findAtivaBySalaEUsuario(salaId, usuario.getId())
            .orElseThrow(() -> new ForbiddenOperationException("Voce precisa entrar na sala antes de participar."));

        if (!ps.isConfirmado()) {
            ps.setConfirmado(Boolean.TRUE);
            ps.setConfirmadoEm(OffsetDateTime.now(ZoneOffset.UTC));
        }
        return ParticipacaoResponseDTO.valueOf(ps);
    }

    @Override
    @Transactional
    public ParticipacaoResponseDTO cancelarConfirmacao(Long salaId, Usuario usuario) {
        Sala sala = salaService.buscarAtivaOuFalhar(salaId);
        validarJanelaConfirmacao(sala);

        ParticipacaoSala ps = participacaoSalaRepository.findAtivaBySalaEUsuario(salaId, usuario.getId())
            .orElseThrow(() -> new ForbiddenOperationException("Voce nao pertence a esta sala."));

        ps.setConfirmado(Boolean.FALSE);
        ps.setConfirmadoEm(null);
        return ParticipacaoResponseDTO.valueOf(ps);
    }

    @Override
    @Transactional
    public void sairDaSala(Long salaId, Usuario usuario) {
        Sala sala = salaService.buscarAtivaOuFalhar(salaId);
        validarJanelaConfirmacao(sala);

        ParticipacaoSala ps = participacaoSalaRepository.findAtivaBySalaEUsuario(salaId, usuario.getId())
            .orElseThrow(() -> new ForbiddenOperationException("Voce nao pertence a esta sala."));

        boolean ehCriador = sala.getCriadoPor() != null && sala.getCriadoPor().getId().equals(usuario.getId());
        if (ehCriador || ps.getPapelSala() == PapelSala.ADMIN_SALA) {
            throw new ConflictException(
                "Quem organizou esta sala nao pode sair dela. Voce pode editar o prazo ou gerenciar os participantes."
            );
        }

        ps.desativar();
        ps.setConfirmado(Boolean.FALSE);
        ps.setConfirmadoEm(null);
    }

    @Override
    @Transactional
    public ResumoParticipacaoAdminResponseDTO obterResumoAdmin(Long salaId) {
        Sala sala = salaService.buscarAtivaOuFalhar(salaId);

        List<ParticipacaoSala> participacoes = participacaoSalaRepository.listarAtivasPorSala(salaId);
        List<ConviteEmail> convitesPendentes = conviteEmailRepository.listarPendentesPorSala(salaId);
        long totalConvidados = conviteEmailRepository.contarAtivosPorSala(salaId);
        long totalPendentesCadastro = conviteEmailRepository.contarAtivosPorSalaEStatus(salaId, StatusConvite.PENDENTE);

        long confirmados = participacoes.stream().filter(ParticipacaoSala::isConfirmado).count();
        long pendentesConfirmacao = participacoes.size() - confirmados;

        List<ParticipanteAdminItemDTO> participantesDto = participacoes.stream()
            .map(ParticipanteAdminItemDTO::valueOf)
            .toList();
        List<ConviteResponseDTO> convitesDto = convitesPendentes.stream()
            .map(ConviteResponseDTO::valueOf)
            .toList();

        String textoWhatsapp = montarTextoWhatsapp(sala, participacoes, convitesPendentes, confirmados);

        return new ResumoParticipacaoAdminResponseDTO(
            sala.getId(),
            sala.getNome(),
            totalConvidados,
            totalPendentesCadastro,
            participacoes.size(),
            confirmados,
            pendentesConfirmacao,
            participantesDto,
            convitesDto,
            textoWhatsapp
        );
    }

    @Override
    @Transactional
    public void inativarParticipante(Long salaId, Long usuarioId, Usuario admin) {
        Sala sala = salaService.buscarAtivaOuFalhar(salaId);
        if (sala.getStatus() == StatusSala.SORTEADA) {
            throw new ConflictException("Nao e possivel remover participante apos o sorteio ja ter sido realizado.");
        }
        ParticipacaoSala ps = participacaoSalaRepository.findAtivaBySalaEUsuario(salaId, usuarioId)
            .orElseThrow(() -> new ResourceNotFoundException("Participante nao encontrado nesta sala."));

        ps.desativar();
        ps.setConfirmado(Boolean.FALSE);
        ps.setConfirmadoEm(null);

        auditoriaService.registrar(
            admin,
            sala,
            AcaoAuditoria.INATIVAR_PARTICIPANTE,
            "Participante ID " + usuarioId + " inativado da sala."
        );
    }

    private void validarJanelaConfirmacao(Sala sala) {
        if (sala.getStatus() != StatusSala.ABERTA) {
            throw new ConflictException("Esta acao nao esta mais disponivel porque a sala esta " + sala.getStatus() + ".");
        }
        OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);
        if (agora.isAfter(sala.getPrazoConfirmacao())) {
            throw new ConflictException("O prazo desta sala ja foi encerrado.");
        }
    }

    private String montarTextoWhatsapp(
        Sala sala,
        List<ParticipacaoSala> participacoes,
        List<ConviteEmail> convitesPendentes,
        long confirmados
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("Amigo Secreto - ").append(sala.getNome()).append("\n");
        sb.append("Codigo da sala: ").append(sala.getCodigoConvite()).append("\n");
        sb.append("Prazo para entrar e preencher desejos: ")
            .append(sala.getPrazoConfirmacao().atZoneSameInstant(LembreteServiceImpl.FUSO_BRASIL).format(FORMATO_PRAZO))
            .append("\n\n");
        sb.append("Participantes na sala (").append(confirmados).append("):\n");
        for (ParticipacaoSala ps : participacoes) {
            if (ps.isConfirmado()) {
                sb.append("- ").append(ps.getUsuario().getNomeCompleto()).append("\n");
            }
        }
        if (!convitesPendentes.isEmpty()) {
            sb.append("\nAinda nao entraram:\n");
            for (ConviteEmail convite : convitesPendentes) {
                String label = convite.getNomeSugerido() != null && !convite.getNomeSugerido().isBlank()
                    ? convite.getNomeSugerido()
                    : "Convidado";
                sb.append("- ").append(label).append(" (use o codigo ").append(sala.getCodigoConvite()).append(")\n");
            }
        }
        sb.append("\nLembrem-se de preencher seu portfolio com sugestoes de presente!");
        return sb.toString().trim();
    }
}
