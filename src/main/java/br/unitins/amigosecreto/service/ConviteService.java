package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.ConviteResponseDTO;
import br.unitins.amigosecreto.dto.ConvitesLoteRequestDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.model.Usuario;
import java.util.List;

public interface ConviteService {

    List<ConviteResponseDTO> adicionarConvites(Long salaId, ConvitesLoteRequestDTO dto, Usuario admin);

    PageResponse<ConviteResponseDTO> listar(Long salaId, int page, int pageSize);

    void desativar(Long salaId, Long conviteId, Usuario admin);
}
