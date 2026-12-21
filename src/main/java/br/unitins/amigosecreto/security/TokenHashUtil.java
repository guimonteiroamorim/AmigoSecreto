package br.unitins.amigosecreto.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

public final class TokenHashUtil {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final char[] ALFABETO_CONVITE = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();

    private TokenHashUtil() {
    }

    /**
     * Gera token opaco criptograficamente forte de 256 bits (32 bytes) em Base64 URL-safe sem padding.
     */
    public static String gerarTokenSeguro256Bits() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Gera codigo de convite de sala com ~60 bits de entropia (12 caracteres sem ambiguidade visual).
     */
    public static String gerarCodigoConvite() {
        StringBuilder sb = new StringBuilder(14);
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) {
                sb.append('-');
            }
            sb.append(ALFABETO_CONVITE[SECURE_RANDOM.nextInt(ALFABETO_CONVITE.length)]);
        }
        return sb.toString();
    }

    /**
     * Calcula hash SHA-256 em hexadecimal minusculo (64 caracteres).
     */
    public static String sha256Hex(String valor) {
        if (valor == null) {
            throw new IllegalArgumentException("Valor para hash nao pode ser nulo.");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(valor.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponivel na JVM.", e);
        }
    }
}
