package br.unitins.amigosecreto.security;

import jakarta.enterprise.context.ApplicationScoped;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Armazenamento server-side de states anti-CSRF de uso unico para o fluxo OAuth2 Google.
 * Combinado com cookie HttpOnly contendo o hash SHA-256 do state (double-submit + server state).
 */
@ApplicationScoped
public class GoogleOAuthStateStore {

    private static final long TTL_SECONDS = 600L; // 10 minutos
    private final ConcurrentHashMap<String, Instant> states = new ConcurrentHashMap<>();
    private final AtomicInteger opsCounter = new AtomicInteger();

    public record GeneratedState(String state, String cookieHash) {}

    public GeneratedState gerar() {
        return gerar(Instant.now());
    }

    public GeneratedState gerar(Instant agora) {
        limparPeriodicamente(agora);
        String state = TokenHashUtil.gerarTokenSeguro256Bits();
        String hash = TokenHashUtil.sha256Hex(state);
        states.put(state, agora.plusSeconds(TTL_SECONDS));
        return new GeneratedState(state, hash);
    }

    public boolean consumirEValidar(String stateParam, String cookieHash) {
        return consumirEValidar(stateParam, cookieHash, Instant.now());
    }

    public boolean consumirEValidar(String stateParam, String cookieHash, Instant agora) {
        if (stateParam == null || stateParam.isBlank() || cookieHash == null || cookieHash.isBlank()) {
            return false;
        }
        Instant expiraEm = states.remove(stateParam);
        if (expiraEm == null || agora.isAfter(expiraEm)) {
            return false;
        }
        String esperado = TokenHashUtil.sha256Hex(stateParam);
        return MessageDigest.isEqual(
            esperado.getBytes(StandardCharsets.UTF_8),
            cookieHash.trim().getBytes(StandardCharsets.UTF_8)
        );
    }

    public void limparTudo() {
        states.clear();
    }

    private void limparPeriodicamente(Instant agora) {
        if (opsCounter.incrementAndGet() % 64 == 0) {
            states.entrySet().removeIf(e -> agora.isAfter(e.getValue()));
        }
    }
}
