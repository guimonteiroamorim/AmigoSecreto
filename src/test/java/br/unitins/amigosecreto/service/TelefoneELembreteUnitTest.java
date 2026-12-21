package br.unitins.amigosecreto.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unitins.amigosecreto.exception.ValidationException;
import br.unitins.amigosecreto.model.CategoriaDestinatarioLembrete;
import br.unitins.amigosecreto.model.Sala;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class TelefoneELembreteUnitTest {

    @Test
    void deveValidarENormalizarTelefonesBrasileiros() {
        assertEquals("+5563999991234", TelefoneUtil.normalizarObrigatorio("(63) 99999-1234"));
        assertEquals("+551133334444", TelefoneUtil.normalizarObrigatorio("1133334444"));
        assertEquals("+5563999991234", TelefoneUtil.normalizarObrigatorio("+55 (63) 99999-1234"));
        assertEquals("(63) 99999-1234", TelefoneUtil.formatar("+5563999991234"));
        assertEquals("(11) 3333-4444", TelefoneUtil.formatar("+551133334444"));
        assertEquals("5563999991234", TelefoneUtil.paraWaMeDigitos("+5563999991234"));
        assertNull(TelefoneUtil.normalizarOpcional("   "));
    }

    @Test
    void deveRejeitarTelefonesInvalidos() {
        assertThrows(ValidationException.class, () -> TelefoneUtil.normalizarObrigatorio(""));
        assertThrows(ValidationException.class, () -> TelefoneUtil.normalizarObrigatorio("12345"));
        assertThrows(ValidationException.class, () -> TelefoneUtil.normalizarObrigatorio("(00) 99999-1234"));
        assertThrows(ValidationException.class, () -> TelefoneUtil.normalizarObrigatorio("(63) 89999-1234"));
    }

    @Test
    void deveGerarLinkWhatsappSeguroEUrlEncoded() {
        String link = LembreteServiceImpl.gerarLinkWhatsapp("+5563999991234", "Olá, Maria! Confirme até 20/12.");
        assertTrue(link.startsWith("https://wa.me/5563999991234?text="));
        assertFalse(link.contains(" "));
        assertFalse(link.contains("+"));
        assertTrue(link.contains("%20"));
    }

    @Test
    void deveRenderizarTemplateComVariaveisSeguras() {
        Sala sala = new Sala();
        sala.setNome("Natal 2026");
        sala.setCodigoConvite("FAM-2026-XYZ");
        sala.setPrazoConfirmacao(OffsetDateTime.of(2026, 12, 20, 23, 0, 0, 0, ZoneOffset.UTC));

        String msg = LembreteServiceImpl.renderizarMensagem(
            sala,
            "Dona Helena",
            CategoriaDestinatarioLembrete.PENDENTE,
            "Oi {nome}! Sala {sala}, codigo {codigo}, prazo {prazo}."
        );

        assertTrue(msg.contains("Dona Helena"));
        assertTrue(msg.contains("Natal 2026"));
        assertTrue(msg.contains("FAM-2026-XYZ"));
        assertTrue(msg.contains("20/12/2026"));
    }
}
