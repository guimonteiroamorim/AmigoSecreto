package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.exception.ValidationException;
import java.util.regex.Pattern;

/**
 * Validacao, normalizacao e formatacao de telefones brasileiros (WhatsApp).
 * Padrao adotado no banco: E.164 brasileiro "+55" + DDD (2 digitos) + numero (8 ou 9 digitos).
 * Exemplo: "+5563999999999".
 */
public final class TelefoneUtil {

    private static final Pattern E164_BR = Pattern.compile("^\\+55[1-9][0-9]{9,10}$");

    private TelefoneUtil() {}

    public static String normalizarObrigatorio(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ValidationException("telefone", "Telefone (WhatsApp) com DDD e obrigatorio.");
        }
        return normalizar(raw);
    }

    public static String normalizarOpcional(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return normalizar(raw);
    }

    private static String normalizar(String raw) {
        String digitos = raw.replaceAll("\\D", "");
        if (digitos.startsWith("0055")) {
            digitos = digitos.substring(2);
        }
        if (digitos.startsWith("55") && (digitos.length() == 12 || digitos.length() == 13)) {
            digitos = digitos.substring(2);
        } else if (digitos.startsWith("0") && (digitos.length() == 11 || digitos.length() == 12)) {
            digitos = digitos.substring(1);
        }

        if (digitos.length() != 10 && digitos.length() != 11) {
            throw new ValidationException(
                "telefone",
                "Informe um telefone brasileiro valido com DDD (10 ou 11 digitos, ex.: (63) 99999-9999)."
            );
        }
        if (digitos.charAt(0) == '0' || digitos.charAt(1) == '0') {
            throw new ValidationException("telefone", "DDD invalido. Informe um telefone brasileiro valido.");
        }
        if (digitos.length() == 11 && digitos.charAt(2) != '9') {
            throw new ValidationException(
                "telefone",
                "Numero de celular com 11 digitos deve iniciar com 9 apos o DDD (ex.: (63) 99999-9999)."
            );
        }

        String e164 = "+55" + digitos;
        if (!E164_BR.matcher(e164).matches()) {
            throw new ValidationException("telefone", "Formato de telefone invalido.");
        }
        return e164;
    }

    /**
     * Formata "+5563999999999" -> "(63) 99999-9999" ou "+556333334444" -> "(63) 3333-4444".
     */
    public static String formatar(String e164) {
        if (e164 == null || e164.isBlank()) {
            return null;
        }
        String digitos = e164.replaceAll("\\D", "");
        if (digitos.startsWith("55") && (digitos.length() == 12 || digitos.length() == 13)) {
            digitos = digitos.substring(2);
        }
        if (digitos.length() == 11) {
            return "(" + digitos.substring(0, 2) + ") " + digitos.substring(2, 7) + "-" + digitos.substring(7);
        }
        if (digitos.length() == 10) {
            return "(" + digitos.substring(0, 2) + ") " + digitos.substring(2, 6) + "-" + digitos.substring(6);
        }
        return e164;
    }

    /**
     * Retorna apenas digitos com DDI 55 para uso em https://wa.me/55...
     */
    public static String paraWaMeDigitos(String e164) {
        if (e164 == null || e164.isBlank()) {
            return null;
        }
        String digitos = e164.replaceAll("\\D", "");
        if (digitos.length() == 10 || digitos.length() == 11) {
            return "55" + digitos;
        }
        return digitos;
    }
}
