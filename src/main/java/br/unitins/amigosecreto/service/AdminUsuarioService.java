package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.AdminCriarUsuarioRequestDTO;
import br.unitins.amigosecreto.dto.AdminEditarUsuarioRequestDTO;
import br.unitins.amigosecreto.dto.PageResponse;
import br.unitins.amigosecreto.dto.UsuarioAdminResponseDTO;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Usuario;

public interface AdminUsuarioService {

    PageResponse<UsuarioAdminResponseDTO> listar(String busca, int page, int pageSize);

    PageResponse<UsuarioAdminResponseDTO> listarFiltrado(
        Long salaId,
        PapelUsuario papel,
        Boolean ativo,
        boolean incluirTestes,
        String busca,
        int page,
        int pageSize
    );

    default PageResponse<UsuarioAdminResponseDTO> listarFiltrado(
        Long salaId,
        PapelUsuario papel,
        Boolean ativo,
        boolean incluirTestes,
        boolean somenteOrganizadores,
        String busca,
        int page,
        int pageSize
    ) {
        return listarFiltrado(salaId, papel, ativo, incluirTestes, busca, page, pageSize);
    }

    UsuarioAdminResponseDTO criarUsuario(AdminCriarUsuarioRequestDTO dto, Usuario admin);

    UsuarioAdminResponseDTO editarUsuario(Long usuarioId, AdminEditarUsuarioRequestDTO dto, Usuario admin);

    UsuarioAdminResponseDTO desativar(Long usuarioId, Usuario admin);

    UsuarioAdminResponseDTO reativar(Long usuarioId, Usuario admin);

    UsuarioAdminResponseDTO promoverAdmin(Long usuarioId, Usuario admin);

    UsuarioAdminResponseDTO revogarAdmin(Long usuarioId, Usuario admin);
}
