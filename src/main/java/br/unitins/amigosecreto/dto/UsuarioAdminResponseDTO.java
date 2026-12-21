package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.service.TelefoneUtil;
import java.time.OffsetDateTime;
import java.util.List;

public record UsuarioAdminResponseDTO(
    Long id,
    String nomeCompleto,
    String email,
    String telefone,
    String telefoneFormatado,
    PapelUsuario papel,
    boolean ativo,
    boolean contaTeste,
    boolean tutorialAdminConcluido,
    OffsetDateTime dataCadastro,
    List<UsuarioSalaResumoDTO> salas
) {
    public static UsuarioAdminResponseDTO valueOf(Usuario u) {
        return valueOf(u, List.of());
    }

    public static UsuarioAdminResponseDTO valueOf(Usuario u, List<UsuarioSalaResumoDTO> salas) {
        return new UsuarioAdminResponseDTO(
            u.getId(),
            u.getNomeCompleto(),
            u.getEmail(),
            u.getTelefone(),
            TelefoneUtil.formatar(u.getTelefone()),
            u.getPapel(),
            u.isAtivo(),
            u.isContaTeste(),
            u.isTutorialAdminConcluido(),
            u.getDataCadastro(),
            salas != null ? List.copyOf(salas) : List.of()
        );
    }
}
