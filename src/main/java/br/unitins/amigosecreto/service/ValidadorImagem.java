package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.exception.UnsupportedMediaException;
import br.unitins.amigosecreto.exception.ValidationException;
import java.util.Locale;
import java.util.Set;

/**
 * Validacao estrita de imagens por tamanho e magic bytes reais.
 * Impede upload de arquivos disfarçados (.exe, .html, .svg renomeados para .jpg/.png).
 */
public final class ValidadorImagem {

    private static final Set<String> CONTENT_TYPES_PERMITIDOS = Set.of(
        "image/jpeg",
        "image/png",
        "image/webp"
    );

    private ValidadorImagem() {
    }

    public record ImagemValidada(String contentTypeReal, String extensao) {}

    public static ImagemValidada validar(byte[] conteudo, String contentTypeDeclarado, long maxBytes) {
        if (conteudo == null || conteudo.length == 0) {
            throw new ValidationException("arquivo", "Arquivo de imagem obrigatorio e nao pode estar vazio.");
        }
        if (conteudo.length > maxBytes) {
            long maxMb = Math.max(1L, maxBytes / (1024L * 1024L));
            throw new ValidationException("arquivo", "A imagem excede o tamanho maximo permitido de " + maxMb + " MB.");
        }

        ImagemValidada detectada = detectarPorMagicBytes(conteudo);
        if (detectada == null) {
            throw new UnsupportedMediaException(
                "Formato de arquivo nao permitido. Envie apenas imagens JPEG, PNG ou WebP validas."
            );
        }

        if (contentTypeDeclarado != null && !contentTypeDeclarado.isBlank()) {
            String declarado = contentTypeDeclarado.split(";")[0].trim().toLowerCase(Locale.ROOT);
            if ("image/jpg".equals(declarado)) {
                declarado = "image/jpeg";
            }
            if (!CONTENT_TYPES_PERMITIDOS.contains(declarado)) {
                throw new UnsupportedMediaException(
                    "Tipo de conteudo nao suportado. Utilize image/jpeg, image/png ou image/webp."
                );
            }
            if (!declarado.equals(detectada.contentTypeReal())) {
                throw new UnsupportedMediaException(
                    "O conteudo real do arquivo nao corresponde ao tipo de imagem informado."
                );
            }
        }

        return detectada;
    }

    public static ImagemValidada detectarPorMagicBytes(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return null;
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF
            && (bytes[1] & 0xFF) == 0xD8
            && (bytes[2] & 0xFF) == 0xFF) {
            return new ImagemValidada("image/jpeg", "jpg");
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0] & 0xFF) == 0x89
            && bytes[1] == 0x50
            && bytes[2] == 0x4E
            && bytes[3] == 0x47
            && bytes[4] == 0x0D
            && bytes[5] == 0x0A
            && bytes[6] == 0x1A
            && bytes[7] == 0x0A) {
            return new ImagemValidada("image/png", "png");
        }
        // WebP: "RIFF" .... "WEBP"
        if (bytes[0] == 0x52 && bytes[1] == 0x49 && bytes[2] == 0x46 && bytes[3] == 0x46
            && bytes[8] == 0x57 && bytes[9] == 0x45 && bytes[10] == 0x42 && bytes[11] == 0x50) {
            return new ImagemValidada("image/webp", "webp");
        }
        return null;
    }
}
