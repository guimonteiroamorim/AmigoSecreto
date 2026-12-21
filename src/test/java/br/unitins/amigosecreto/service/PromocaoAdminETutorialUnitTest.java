package br.unitins.amigosecreto.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unitins.amigosecreto.dto.UsuarioAdminResponseDTO;
import br.unitins.amigosecreto.dto.UsuarioMeResponseDTO;
import br.unitins.amigosecreto.exception.ValidationException;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.TipoTutorial;
import br.unitins.amigosecreto.model.Usuario;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class PromocaoAdminETutorialUnitTest {

    @Test
    void deveCalcularFlagsDeTutorialCorretamenteParaParticipanteEAdminRecemPromovido() {
        Usuario u = new Usuario();
        u.setId(1L);
        u.setNomeCompleto("Maria Familia");
        u.setEmail("maria@familia.local");
        u.setPapel(PapelUsuario.PARTICIPANTE);

        Portfolio p = new Portfolio();
        p.setUsuario(u);
        p.setNomeExibicao("Maria");

        // 1. Participante novo: exibe tutorial de participante, nunca de admin
        UsuarioMeResponseDTO dto1 = UsuarioMeResponseDTO.valueOf(u, p);
        assertFalse(dto1.tutorialParticipanteConcluido());
        assertFalse(dto1.tutorialAdminConcluido());
        assertTrue(dto1.deveExibirTutorialParticipante());
        assertFalse(dto1.deveExibirTutorialAdmin());

        // 2. Participante conclui tutorial de participante
        u.setTutorialParticipanteConcluidoEm(OffsetDateTime.now(ZoneOffset.UTC));
        UsuarioMeResponseDTO dto2 = UsuarioMeResponseDTO.valueOf(u, p);
        assertTrue(dto2.tutorialParticipanteConcluido());
        assertFalse(dto2.deveExibirTutorialParticipante());
        assertFalse(dto2.deveExibirTutorialAdmin());

        // 3. Promovida a ADMIN com tutorialAdminConcluidoEm == null -> dispara tutorial de Admin!
        u.setPapel(PapelUsuario.ADMIN);
        UsuarioMeResponseDTO dto3 = UsuarioMeResponseDTO.valueOf(u, p);
        assertEquals(PapelUsuario.ADMIN, dto3.papel());
        assertTrue(dto3.tutorialParticipanteConcluido());
        assertFalse(dto3.tutorialAdminConcluido());
        assertFalse(dto3.deveExibirTutorialParticipante());
        assertTrue(dto3.deveExibirTutorialAdmin());

        UsuarioAdminResponseDTO adminDto = UsuarioAdminResponseDTO.valueOf(u);
        assertEquals(PapelUsuario.ADMIN, adminDto.papel());
        assertFalse(adminDto.tutorialAdminConcluido());

        // 4. Conclui tutorial de ADMIN
        u.setTutorialAdminConcluidoEm(OffsetDateTime.now(ZoneOffset.UTC));
        UsuarioMeResponseDTO dto4 = UsuarioMeResponseDTO.valueOf(u, p);
        assertTrue(dto4.tutorialAdminConcluido());
        assertFalse(dto4.deveExibirTutorialAdmin());
        assertTrue(UsuarioAdminResponseDTO.valueOf(u).tutorialAdminConcluido());
    }

    @Test
    void tipoTutorialParseDeveAceitarCaseInsensitiveERejeitarInvalido() {
        assertEquals(TipoTutorial.PARTICIPANTE, TipoTutorial.parse("participante"));
        assertEquals(TipoTutorial.ADMIN, TipoTutorial.parse(" ADMIN "));
        assertThrows(ValidationException.class, () -> TipoTutorial.parse("invalido"));
        assertThrows(ValidationException.class, () -> TipoTutorial.parse(" "));
        assertThrows(ValidationException.class, () -> TipoTutorial.parse(null));
    }
}
