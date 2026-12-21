package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.FamiliaPerfilResponseDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.dto.PortfolioRequestDTO;
import br.unitins.amigosecreto.dto.PortfolioResponseDTO;
import br.unitins.amigosecreto.model.Usuario;

public interface PortfolioService {

    PortfolioResponseDTO buscarMeu(Usuario usuario);

    PortfolioResponseDTO atualizarMeu(PortfolioRequestDTO dto, Usuario usuario);

    PortfolioResponseDTO atualizarFoto(Usuario usuario, byte[] conteudo, String contentTypeDeclarado);

    void removerFoto(Usuario usuario);

    ArmazenamentoFotoService.ConteudoFoto baixarMinhaFoto(Usuario usuario);

    PageResponse<PortfolioResponseDTO> listarDaSala(
        Long salaId,
        String busca,
        Usuario solicitante,
        boolean isAdmin,
        int page,
        int pageSize
    );

    PortfolioResponseDTO buscarDaSala(Long salaId, Long usuarioId, Usuario solicitante, boolean isAdmin);

    ArmazenamentoFotoService.ConteudoFoto baixarFotoDaSala(
        Long salaId,
        Long usuarioId,
        Usuario solicitante,
        boolean isAdmin
    );

    PageResponse<FamiliaPerfilResponseDTO> listarFamilia(
        Long salaId,
        String busca,
        Usuario solicitante,
        boolean isAdmin,
        int page,
        int pageSize
    );

    FamiliaPerfilResponseDTO buscarPerfilFamiliar(Long usuarioId, Usuario solicitante, boolean isAdmin);

    ArmazenamentoFotoService.ConteudoFoto baixarFotoFamiliar(Long usuarioId, Usuario solicitante, boolean isAdmin);
}
