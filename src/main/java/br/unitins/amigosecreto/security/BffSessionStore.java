package br.unitins.amigosecreto.security;

import jakarta.enterprise.context.ApplicationScoped;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Armazenamento thread-safe de sessoes BFF em memoria.
 *
 * NOTA ARQUITETURAL: este store em memoria atende perfeitamente deploys single-node
 * (como o ambiente familiar atual). Em eventual escala horizontal com multiplas
 * replicas do backend, substitua esta implementacao por Redis ou tabela dedicada no PostgreSQL.
 */
@ApplicationScoped
public class BffSessionStore {

    private final ConcurrentHashMap<String, BffSession> sessions = new ConcurrentHashMap<>();
    private final AtomicInteger opsCounter = new AtomicInteger();

    @ConfigProperty(name = "app.security.session.idle-timeout-seconds", defaultValue = "28800")
    long idleTimeoutSeconds;

    @ConfigProperty(name = "app.security.session.max-lifespan-seconds", defaultValue = "86400")
    long maxLifespanSeconds;

    public BffSessionStore() {
        this.idleTimeoutSeconds = 28800L;
        this.maxLifespanSeconds = 86400L;
    }

    public BffSessionStore(long idleTimeoutSeconds, long maxLifespanSeconds) {
        this.idleTimeoutSeconds = idleTimeoutSeconds;
        this.maxLifespanSeconds = maxLifespanSeconds;
    }

    public BffSession criarSessao(
        Long usuarioId,
        String keycloakId,
        String email,
        Set<String> roles,
        String accessToken,
        String refreshToken,
        Instant accessTokenExpiresAt
    ) {
        limparPeriodicamente(Instant.now());
        Instant agora = Instant.now();
        String sessionId = TokenHashUtil.gerarTokenSeguro256Bits();
        BffSession session = new BffSession(
            sessionId,
            usuarioId,
            keycloakId,
            email,
            Set.copyOf(roles),
            accessToken,
            refreshToken,
            accessTokenExpiresAt,
            agora,
            agora
        );
        sessions.put(sessionId, session);
        return session;
    }

    public Optional<BffSession> buscarValida(String sessionId) {
        return buscarValida(sessionId, Instant.now());
    }

    public Optional<BffSession> buscarValida(String sessionId, Instant agora) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        limparPeriodicamente(agora);
        BffSession current = sessions.get(sessionId);
        if (current == null) {
            return Optional.empty();
        }
        if (estaExpirada(current, agora)) {
            sessions.remove(sessionId, current);
            return Optional.empty();
        }
        BffSession touched = current.comAcessoAtualizado(agora);
        sessions.replace(sessionId, current, touched);
        return Optional.of(touched);
    }

    public Optional<BffSession> atualizarTokens(
        String sessionId,
        String novoAccessToken,
        String novoRefreshToken,
        Instant novoExpiresAt,
        Set<String> novasRoles
    ) {
        Instant agora = Instant.now();
        BffSession atualizada = sessions.computeIfPresent(sessionId, (id, existing) -> {
            if (estaExpirada(existing, agora)) {
                return null;
            }
            return existing.comTokensAtualizados(novoAccessToken, novoRefreshToken, novoExpiresAt, novasRoles, agora);
        });
        return Optional.ofNullable(atualizada);
    }

    public Optional<BffSession> invalidar(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(sessions.remove(sessionId));
    }

    public int invalidarPorUsuarioId(Long usuarioId) {
        if (usuarioId == null) {
            return 0;
        }
        int removidas = 0;
        for (var entry : sessions.entrySet()) {
            if (usuarioId.equals(entry.getValue().usuarioId())) {
                if (sessions.remove(entry.getKey(), entry.getValue())) {
                    removidas++;
                }
            }
        }
        return removidas;
    }

    public int limparExpiradas(Instant agora) {
        int removidas = 0;
        for (var entry : sessions.entrySet()) {
            if (estaExpirada(entry.getValue(), agora)) {
                if (sessions.remove(entry.getKey(), entry.getValue())) {
                    removidas++;
                }
            }
        }
        return removidas;
    }

    public int tamanhoAtual() {
        return sessions.size();
    }

    public void limparTudo() {
        sessions.clear();
    }

    private boolean estaExpirada(BffSession session, Instant agora) {
        Instant limiteIdle = session.lastAccessedAt().plus(Duration.ofSeconds(idleTimeoutSeconds));
        Instant limiteMax = session.createdAt().plus(Duration.ofSeconds(maxLifespanSeconds));
        return agora.isAfter(limiteIdle) || agora.isAfter(limiteMax);
    }

    private void limparPeriodicamente(Instant agora) {
        if (opsCounter.incrementAndGet() % 128 == 0) {
            limparExpiradas(agora);
        }
    }
}
