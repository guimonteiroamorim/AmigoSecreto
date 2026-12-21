package br.unitins.amigosecreto.model;

import br.unitins.amigosecreto.exception.ValidationException;
import java.util.Locale;

public enum TipoTutorial {
    PARTICIPANTE,
    ADMIN;

    public static TipoTutorial parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ValidationException("tipo", "Tipo de tutorial obrigatorio (PARTICIPANTE ou ADMIN).");
        }
        try {
            return TipoTutorial.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("tipo", "Tipo de tutorial invalido. Valores aceitos: PARTICIPANTE ou ADMIN.");
        }
    }
}
