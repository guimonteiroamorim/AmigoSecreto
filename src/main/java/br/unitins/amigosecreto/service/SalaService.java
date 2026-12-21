package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.AlterarPrazoRequestDTO;
import br.unitins.amigosecreto.dto.EntrarSalaRequestDTO;
import br.unitins.amigosecreto.dto.ExcluirSalaRequestDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.dto.SalaRequestDTO;
import br.unitins.amigosecreto.dto.SalaResponseDTO;
import br.unitins.amigosecreto.dto.SalaUpdateRequestDTO;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.Usuario;

public interface SalaService {

    SalaResponseDTO criar(SalaRequestDTO dto, Usuario criador);

    PageResponse<SalaResponseDTO> listar(Usuario usuario, boolean isAdmin, int page, int pageSize);

    SalaResponseDTO buscarDetalhes(Long salaId, Usuario usuario, boolean isAdmin);

    SalaResponseDTO atualizar(Long salaId, SalaUpdateRequestDTO dto, Usuario solicitante);

    SalaResponseDTO alterarPrazo(Long salaId, AlterarPrazoRequestDTO dto, Usuario solicitante);

    SalaResponseDTO rotacionarCodigoConvite(Long salaId, Usuario solicitante);

    SalaResponseDTO entrarComCodigo(EntrarSalaRequestDTO dto, Usuario usuario);

    void excluirSala(Long salaId, ExcluirSalaRequestDTO dto, Usuario solicitante);

    Sala buscarAtivaOuFalhar(Long salaId);

    void validarAcessoSala(Long salaId, Usuario usuario, boolean isAdmin);

    Sala exigirAdminDaSala(Long salaId, Usuario usuario, boolean isGlobalAdmin);

    boolean podeGerenciarSala(Sala sala, Usuario usuario, boolean isGlobalAdmin);
}
