package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.ConviteItemRequestDTO;
import br.unitins.amigosecreto.dto.ConviteResponseDTO;
import br.unitins.amigosecreto.dto.ConvitesLoteRequestDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.exception.ResourceNotFoundException;
import br.unitins.amigosecreto.model.ConviteEmail;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusConvite;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.ConviteEmailRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@ApplicationScoped
public class ConviteServiceImpl implements ConviteService {

    @Inject
    SalaService salaService;

    @Inject
    ConviteEmailRepository conviteEmailRepository;

    @Inject
    UsuarioRepository usuarioRepository;

    @Override
    @Transactional
    public List<ConviteResponseDTO> adicionarConvites(Long salaId, ConvitesLoteRequestDTO dto, Usuario admin) {
        Sala sala = salaService.buscarAtivaOuFalhar(salaId);
        List<ConviteResponseDTO> resultado = new ArrayList<>();
        Set<String> processados = new HashSet<>();

        for (ConviteItemRequestDTO item : dto.convites()) {
            String emailNormalizado = item.email().trim().toLowerCase(Locale.ROOT);
            if (!processados.add(emailNormalizado)) {
                continue;
            }
            String telefoneE164 = TelefoneUtil.normalizarOpcional(item.telefone());
            var existente = conviteEmailRepository.findAtivoBySalaEEmail(salaId, emailNormalizado);
            if (existente.isPresent()) {
                ConviteEmail convExistente = existente.get();
                if (telefoneE164 != null && (convExistente.getTelefone() == null || convExistente.getTelefone().isBlank())) {
                    convExistente.setTelefone(telefoneE164);
                }
                resultado.add(ConviteResponseDTO.valueOf(convExistente));
                continue;
            }

            ConviteEmail convite = new ConviteEmail();
            convite.setSala(sala);
            convite.setEmail(emailNormalizado);
            convite.setNomeSugerido(item.nomeSugerido() != null ? item.nomeSugerido().trim() : null);
            convite.setTelefone(telefoneE164);

            boolean jaCadastrado = usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                .filter(Usuario::isAtivo)
                .isPresent();
            convite.setStatus(jaCadastrado ? StatusConvite.CADASTRADO : StatusConvite.PENDENTE);

            conviteEmailRepository.persist(convite);
            resultado.add(ConviteResponseDTO.valueOf(convite));
        }

        return resultado;
    }

    @Override
    @Transactional
    public PageResponse<ConviteResponseDTO> listar(Long salaId, int page, int pageSize) {
        salaService.buscarAtivaOuFalhar(salaId);
        int safePage = PageResponse.sanitizePage(page);
        int safeSize = PageResponse.sanitizePageSize(pageSize);

        List<ConviteResponseDTO> items = conviteEmailRepository
            .listarAtivosPorSalaPaginado(salaId, safePage, safeSize)
            .stream()
            .map(ConviteResponseDTO::valueOf)
            .toList();
        long total = conviteEmailRepository.contarAtivosPorSala(salaId);
        return PageResponse.of(items, safePage, safeSize, total);
    }

    @Override
    @Transactional
    public void desativar(Long salaId, Long conviteId, Usuario admin) {
        salaService.buscarAtivaOuFalhar(salaId);
        ConviteEmail convite = conviteEmailRepository.findAtivoByIdESala(conviteId, salaId)
            .orElseThrow(() -> new ResourceNotFoundException("Convite nao encontrado nesta sala."));
        convite.desativar();
    }
}
