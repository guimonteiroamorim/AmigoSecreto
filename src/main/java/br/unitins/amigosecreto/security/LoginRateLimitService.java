package br.unitins.amigosecreto.security;

import br.unitins.amigosecreto.exception.LoginRateLimitException;
import io.vertx.core.http.HttpServerRequest;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Rate limiter em memoria por janela deslizante com limpeza periodica anti-exaustao de RAM.
 */
@ApplicationScoped
public class LoginRateLimitService {

    private final ConcurrentHashMap<String, Deque<Instant>> buckets = new ConcurrentHashMap<>();
    private final AtomicInteger opsCounter = new AtomicInteger();

    @ConfigProperty(name = "app.security.trust-proxy-headers", defaultValue = "false")
    boolean trustProxyHeaders;

    @ConfigProperty(name = "app.security.ratelimit.login-max", defaultValue = "10")
    int loginMax;

    @ConfigProperty(name = "app.security.ratelimit.login-window-seconds", defaultValue = "60")
    long loginWindowSeconds;

    @ConfigProperty(name = "app.security.ratelimit.register-max", defaultValue = "5")
    int registerMax;

    @ConfigProperty(name = "app.security.ratelimit.register-window-seconds", defaultValue = "60")
    long registerWindowSeconds;

    @ConfigProperty(name = "app.security.ratelimit.reset-max", defaultValue = "5")
    int resetMax;

    @ConfigProperty(name = "app.security.ratelimit.reset-window-seconds", defaultValue = "300")
    long resetWindowSeconds;

    @ConfigProperty(name = "app.security.ratelimit.entrar-sala-max", defaultValue = "10")
    int entrarSalaMax;

    @ConfigProperty(name = "app.security.ratelimit.entrar-sala-window-seconds", defaultValue = "60")
    long entrarSalaWindowSeconds;

    @ConfigProperty(name = "app.security.ratelimit.lembrete-manual-cooldown-seconds", defaultValue = "300")
    long lembreteManualCooldownSeconds;

    public LoginRateLimitService() {
        this.loginMax = 10;
        this.loginWindowSeconds = 60;
        this.registerMax = 5;
        this.registerWindowSeconds = 60;
        this.resetMax = 5;
        this.resetWindowSeconds = 300;
        this.entrarSalaMax = 10;
        this.entrarSalaWindowSeconds = 60;
        this.lembreteManualCooldownSeconds = 300;
    }

    public String extrairIpCliente(HttpServerRequest request) {
        if (request == null) {
            return "unknown";
        }
        if (trustProxyHeaders) {
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                return xff.split(",")[0].trim();
            }
        }
        return request.remoteAddress() != null && request.remoteAddress().hostAddress() != null
            ? request.remoteAddress().hostAddress()
            : "unknown";
    }

    public void verificarLogin(String chave) {
        verificar("login:" + chave, loginMax, loginWindowSeconds,
            "Muitas tentativas de login. Aguarde antes de tentar novamente.");
    }

    public void verificarRegistro(String chave) {
        verificar("register:" + chave, registerMax, registerWindowSeconds,
            "Muitas tentativas de cadastro. Aguarde antes de tentar novamente.");
    }

    public void verificarResetSenha(String chave) {
        verificar("reset:" + chave, resetMax, resetWindowSeconds,
            "Muitas solicitacoes de redefinicao de senha. Aguarde antes de tentar novamente.");
    }

    public void verificarEntrarSala(String chave) {
        verificar("entrar-sala:" + chave, entrarSalaMax, entrarSalaWindowSeconds,
            "Muitas tentativas de entrada por codigo. Aguarde antes de tentar novamente.");
    }

    public void verificarDisparoLembreteManual(Long salaId) {
        verificar("lembrete-manual:sala:" + salaId, 1, lembreteManualCooldownSeconds,
            "Aguarde o intervalo minimo antes de disparar lembretes manuais novamente para esta sala.");
    }

    public void verificar(String bucketKey, int maxRequests, long windowSeconds, String mensagem) {
        Instant agora = Instant.now();
        if (opsCounter.incrementAndGet() % 256 == 0) {
            limparAntigos(agora);
        }
        Instant corte = agora.minusSeconds(windowSeconds);
        Deque<Instant> timestamps = buckets.computeIfAbsent(bucketKey, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(corte)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                Instant maisAntigo = timestamps.peekFirst();
                long retryAfter = maisAntigo == null
                    ? windowSeconds
                    : Math.max(1L, Duration.between(agora, maisAntigo.plusSeconds(windowSeconds)).toSeconds());
                throw new LoginRateLimitException(mensagem, retryAfter);
            }
            timestamps.addLast(agora);
        }
    }

    public void limparTudo() {
        buckets.clear();
    }

    private void limparAntigos(Instant agora) {
        Instant corteMaximo = agora.minusSeconds(Math.max(3600L, Math.max(resetWindowSeconds, lembreteManualCooldownSeconds)));
        buckets.entrySet().removeIf(entry -> {
            Deque<Instant> deque = entry.getValue();
            synchronized (deque) {
                while (!deque.isEmpty() && !deque.peekFirst().isAfter(corteMaximo)) {
                    deque.pollFirst();
                }
                return deque.isEmpty();
            }
        });
    }
}
