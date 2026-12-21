package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.service.TelefoneUtil;

public record UsuarioMeResponseDTO(
    Long id,
    String nomeCompleto,
    String email,
    String telefone,
    String telefoneFormatado,
    PapelUsuario papel,
    boolean portfolioPreenchido,
    boolean possuiFoto,
    boolean possuiSenhaLocal,
    boolean tutorialParticipanteConcluido,
    boolean tutorialAdminConcluido,
    boolean deveExibirTutorialParticipante,
    boolean deveExibirTutorialAdmin
) {
    public static UsuarioMeResponseDTO valueOf(Usuario usuario, Portfolio portfolio) {
        boolean preenchido = portfolio != null
            && portfolio.getDesejosPresente() != null
            && !portfolio.getDesejosPresente().isBlank();
        boolean foto = portfolio != null && portfolio.possuiFoto();
        boolean tutParticipante = usuario.isTutorialParticipanteConcluido();
        boolean tutAdmin = usuario.isTutorialAdminConcluido();
        boolean exibirParticipante = !tutParticipante;
        boolean exibirAdmin = usuario.getPapel() == PapelUsuario.ADMIN && !tutAdmin;
        return new UsuarioMeResponseDTO(
            usuario.getId(),
            usuario.getNomeCompleto(),
            usuario.getEmail(),
            usuario.getTelefone(),
            TelefoneUtil.formatar(usuario.getTelefone()),
            usuario.getPapel(),
            preenchido,
            foto,
            usuario.isPossuiSenhaLocal(),
            tutParticipante,
            tutAdmin,
            exibirParticipante,
            exibirAdmin
        );
    }
}
