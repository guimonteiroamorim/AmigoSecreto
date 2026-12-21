package br.unitins.amigosecreto.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unitins.amigosecreto.exception.LoginRateLimitException;
import br.unitins.amigosecreto.exception.UnsupportedMediaException;
import br.unitins.amigosecreto.exception.ValidationException;
import br.unitins.amigosecreto.service.EmailNotificacaoServiceImpl;
import br.unitins.amigosecreto.service.ValidadorImagem;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BffSecurityUnitTest {

    @Test
    void bffSessionStoreDeveCriarValidarExpirarEInvalidarSessoes() {
        BffSessionStore store = new BffSessionStore(60, 300);
        Instant agora = Instant.now();

        BffSession s1 = store.criarSessao(10L, "kc-10", "a@b.com", Set.of("PARTICIPANTE"), "at", "rt", agora.plusSeconds(300));
        BffSession s2 = store.criarSessao(10L, "kc-10", "a@b.com", Set.of("PARTICIPANTE"), "at2", "rt2", agora.plusSeconds(300));

        assertNotEquals(s1.sessionId(), s2.sessionId());
        assertTrue(s1.sessionId().length() >= 40);
        assertTrue(store.buscarValida(s1.sessionId(), agora.plusSeconds(10)).isPresent());

        // Expiracao por idle timeout (> 60s sem acesso)
        assertTrue(store.buscarValida(s1.sessionId(), agora.plusSeconds(120)).isEmpty());

        // Invalidacao por usuarioId limpa sessoes remanescentes do mesmo usuario
        assertEquals(1, store.invalidarPorUsuarioId(10L));
        assertTrue(store.buscarValida(s2.sessionId(), agora.plusSeconds(5)).isEmpty());
    }

    @Test
    void rateLimitDeveRetornarExcecao429ComRetryAfterAoExcederLimite() {
        LoginRateLimitService limiter = new LoginRateLimitService();
        for (int i = 0; i < 3; i++) {
            limiter.verificar("teste-bucket", 3, 60, "Limite excedido");
        }
        LoginRateLimitException ex = assertThrows(
            LoginRateLimitException.class,
            () -> limiter.verificar("teste-bucket", 3, 60, "Limite excedido")
        );
        assertTrue(ex.getRetryAfterSeconds() >= 1);
    }

    @Test
    void tokenHashUtilDeveGerarSha256Hex64CharsECodigoConviteUnico() {
        String token = TokenHashUtil.gerarTokenSeguro256Bits();
        String hash1 = TokenHashUtil.sha256Hex(token);
        String hash2 = TokenHashUtil.sha256Hex(token);
        assertEquals(64, hash1.length());
        assertEquals(hash1, hash2);
        assertNotEquals(token, hash1);

        String c1 = TokenHashUtil.gerarCodigoConvite();
        String c2 = TokenHashUtil.gerarCodigoConvite();
        assertEquals(14, c1.length()); // XXXX-XXXX-XXXX
        assertNotEquals(c1, c2);
    }

    @Test
    void validadorImagemDeveAceitarPngJpegWebpERejeitarArquivosMaliciososEAcimaDoLimite() {
        long max5Mb = 5L * 1024L * 1024L;

        byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        byte[] jpeg = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 0x4A, 0x46, 0x49, 0x46, 0, 1};
        byte[] webp = new byte[] {'R', 'I', 'F', 'F', 0x24, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};

        assertEquals("image/png", ValidadorImagem.validar(png, "image/png", max5Mb).contentTypeReal());
        assertEquals("image/jpeg", ValidadorImagem.validar(jpeg, "image/jpeg", max5Mb).contentTypeReal());
        assertEquals("image/webp", ValidadorImagem.validar(webp, "image/webp", max5Mb).contentTypeReal());

        // HTML disfarcado de JPEG -> 415
        byte[] htmlDisfarcado = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        assertThrows(UnsupportedMediaException.class, () -> ValidadorImagem.validar(htmlDisfarcado, "image/jpeg", max5Mb));

        // EXE (MZ) disfarcado de PNG -> 415
        byte[] exeDisfarcado = new byte[] {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0, 4, 0, 0, 0};
        assertThrows(UnsupportedMediaException.class, () -> ValidadorImagem.validar(exeDisfarcado, "image/png", max5Mb));

        // Magic bytes PNG declarados como JPEG -> 415
        assertThrows(UnsupportedMediaException.class, () -> ValidadorImagem.validar(png, "image/jpeg", max5Mb));

        // Acima de 5 MB -> 400
        byte[] gigante = new byte[(int) max5Mb + 1];
        System.arraycopy(png, 0, gigante, 0, png.length);
        assertThrows(ValidationException.class, () -> ValidadorImagem.validar(gigante, "image/png", max5Mb));

        // Vazio -> 400
        assertThrows(ValidationException.class, () -> ValidadorImagem.validar(new byte[0], "image/png", max5Mb));
    }

    @Test
    void escaparHtmlDeveNeutralizarHtmlInjectionEmEmails() {
        String escapado = EmailNotificacaoServiceImpl.escaparHtml("<script>alert('xss')</script> & \"Maria\"");
        assertFalse(escapado.contains("<script>"));
        assertTrue(escapado.contains("&lt;script&gt;"));
        assertTrue(escapado.contains("&amp;"));
        assertTrue(escapado.contains("&quot;Maria&quot;"));
    }
}
