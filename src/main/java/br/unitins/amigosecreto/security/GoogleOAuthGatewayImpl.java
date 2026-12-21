package br.unitins.amigosecreto.security;

import br.unitins.amigosecreto.exception.ForbiddenOperationException;
import br.unitins.amigosecreto.exception.KeycloakIntegrationException;
import br.unitins.amigosecreto.exception.UnauthorizedOperationException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.math.BigInteger;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Integracao OAuth 2.0 Authorization Code direta com o Google e validacao criptografica
 * server-side (RS256 + JWKS oficial) do id_token, sem expor tokens ao navegador.
 */
@ApplicationScoped
public class GoogleOAuthGatewayImpl implements GoogleOAuthGateway {

    private static final Logger LOG = Logger.getLogger(GoogleOAuthGatewayImpl.class);
    private static final Set<String> ISSUERS_VALIDOS = Set.of("https://accounts.google.com", "accounts.google.com");
    private static final long JWKS_CACHE_SECONDS = 3600L;
    private static final long CLOCK_SKEW_SECONDS = 60L;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "app.google.client-id")
    Optional<String> clientId;

    @ConfigProperty(name = "app.google.client-secret")
    Optional<String> clientSecret;

    @ConfigProperty(name = "app.google.redirect-uri", defaultValue = "http://localhost:4200/api/auth/google/callback")
    Optional<String> redirectUri;

    @ConfigProperty(name = "app.google.auth-url", defaultValue = "https://accounts.google.com/o/oauth2/v2/auth")
    String authUrl;

    @ConfigProperty(name = "app.google.token-url", defaultValue = "https://oauth2.googleapis.com/token")
    String tokenUrl;

    @ConfigProperty(name = "app.google.jwks-url", defaultValue = "https://www.googleapis.com/oauth2/v3/certs")
    String jwksUrl;

    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .build();

    private volatile Map<String, RSAPublicKey> jwksCache = Map.of();
    private volatile Instant jwksCacheExpiraEm = Instant.EPOCH;

    @Override
    public boolean isConfigurado() {
        return valorReal(clientId.orElse(null))
            && valorReal(clientSecret.orElse(null))
            && valorReal(redirectUri.orElse(null));
    }

    @Override
    public String construirUrlAutorizacao(String state) {
        return authUrl
            + "?client_id=" + urlEncode(clientId.orElse("").trim())
            + "&redirect_uri=" + urlEncode(redirectUri.orElse("").trim())
            + "&response_type=code"
            + "&scope=" + urlEncode("openid email profile")
            + "&state=" + urlEncode(state)
            + "&prompt=select_account";
    }

    @Override
    public GoogleClaims trocarCodigoEValidarIdToken(String code) {
        if (!isConfigurado()) {
            throw new ForbiddenOperationException("Login com Google nao esta configurado neste ambiente.");
        }
        if (code == null || code.isBlank()) {
            throw new UnauthorizedOperationException("Codigo de autorizacao do Google ausente.");
        }

        String cid = clientId.orElse("").trim();
        String csec = clientSecret.orElse("").trim();
        String ruri = redirectUri.orElse("").trim();

        String formBody = "code=" + urlEncode(code.trim())
            + "&client_id=" + urlEncode(cid)
            + "&client_secret=" + urlEncode(csec)
            + "&redirect_uri=" + urlEncode(ruri)
            + "&grant_type=authorization_code";

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(tokenUrl))
            .timeout(Duration.ofSeconds(10))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(formBody))
            .build();

        HttpResponse<String> resp;
        try {
            resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            LOG.errorf("Falha de comunicacao ao trocar codigo OAuth com o Google (%s).", ex.getClass().getSimpleName());
            throw new KeycloakIntegrationException("Nao foi possivel comunicar com o Google no momento.", ex);
        }

        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            LOG.warnf("Google token endpoint rejeitou a troca de codigo (HTTP %d).", resp.statusCode());
            throw new UnauthorizedOperationException("Nao foi possivel concluir a autenticacao com o Google. Tente novamente.");
        }

        String idToken;
        try {
            JsonNode root = objectMapper.readTree(resp.body());
            idToken = root.path("id_token").asString("");
        } catch (Exception ex) {
            LOG.error("Falha ao interpretar resposta do token endpoint do Google.");
            throw new UnauthorizedOperationException("Resposta invalida do Google.");
        }

        if (idToken.isBlank()) {
            throw new UnauthorizedOperationException("Google nao retornou um id_token valido.");
        }

        return validarIdToken(
            idToken,
            cid,
            kid -> obterChavePublicaGoogle(kid),
            Instant.now(),
            objectMapper
        );
    }

    /**
     * Valida assinatura RS256 e claims obrigatorias (iss, aud, exp, sub, email, email_verified) do id_token Google.
     * Metodo estatico para facilitar testes unitarios criptograficos sem dependencia de rede.
     */
    public static GoogleClaims validarIdToken(
        String idToken,
        String expectedClientId,
        Function<String, RSAPublicKey> keyResolver,
        Instant agora,
        ObjectMapper mapper
    ) {
        if (idToken == null || idToken.isBlank()) {
            throw new UnauthorizedOperationException("id_token do Google ausente.");
        }
        String[] parts = idToken.split("\\.");
        if (parts.length != 3) {
            throw new UnauthorizedOperationException("id_token do Google em formato invalido.");
        }

        JsonNode header;
        JsonNode payload;
        byte[] signatureBytes;
        try {
            header = mapper.readTree(Base64.getUrlDecoder().decode(parts[0]));
            payload = mapper.readTree(Base64.getUrlDecoder().decode(parts[1]));
            signatureBytes = Base64.getUrlDecoder().decode(parts[2]);
        } catch (Exception ex) {
            throw new UnauthorizedOperationException("Nao foi possivel decodificar o id_token do Google.");
        }

        String alg = header.path("alg").asString("");
        String kid = header.path("kid").asString("");
        if (!"RS256".equals(alg) || kid.isBlank()) {
            throw new UnauthorizedOperationException("Algoritmo ou identificador de chave do id_token invalido.");
        }

        RSAPublicKey publicKey = keyResolver.apply(kid);
        if (publicKey == null) {
            throw new UnauthorizedOperationException("Chave publica do Google nao encontrada para validar a assinatura.");
        }

        try {
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initVerify(publicKey);
            sig.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            if (!sig.verify(signatureBytes)) {
                throw new UnauthorizedOperationException("Assinatura do id_token do Google invalida.");
            }
        } catch (UnauthorizedOperationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new UnauthorizedOperationException("Falha ao verificar assinatura criptografica do Google.");
        }

        String iss = payload.path("iss").asString("");
        if (!ISSUERS_VALIDOS.contains(iss)) {
            throw new UnauthorizedOperationException("Emissor (iss) do token Google invalido.");
        }

        String aud = payload.path("aud").asString("");
        if (expectedClientId == null || expectedClientId.isBlank() || !expectedClientId.equals(aud)) {
            throw new UnauthorizedOperationException("Publico (aud) do token Google nao corresponde a esta aplicacao.");
        }

        long exp = payload.path("exp").asLong(0L);
        if (exp <= 0L || Instant.ofEpochSecond(exp).plusSeconds(CLOCK_SKEW_SECONDS).isBefore(agora)) {
            throw new UnauthorizedOperationException("Token de autenticacao do Google expirado.");
        }

        String sub = payload.path("sub").asString("");
        String email = payload.path("email").asString("").trim().toLowerCase(Locale.ROOT);
        boolean emailVerified = payload.path("email_verified").asBoolean(false);
        String nome = payload.path("name").asString("").trim();

        if (sub.isBlank() || email.isBlank()) {
            throw new UnauthorizedOperationException("Dados de identidade incompletos retornados pelo Google.");
        }
        if (!emailVerified) {
            throw new ForbiddenOperationException("Seu e-mail do Google precisa estar verificado para entrar.");
        }
        if (nome.isBlank()) {
            int arroba = email.indexOf('@');
            nome = arroba > 0 ? email.substring(0, arroba) : "Familiar";
        }
        if (nome.length() > 120) {
            nome = nome.substring(0, 120);
        }

        return new GoogleClaims(sub, email, nome, true);
    }

    private RSAPublicKey obterChavePublicaGoogle(String kid) {
        Instant agora = Instant.now();
        RSAPublicKey cached = jwksCache.get(kid);
        if (cached != null && agora.isBefore(jwksCacheExpiraEm)) {
            return cached;
        }
        atualizarJwks(agora);
        return jwksCache.get(kid);
    }

    private synchronized void atualizarJwks(Instant agora) {
        if (!jwksCache.isEmpty() && agora.isBefore(jwksCacheExpiraEm)) {
            // Se o kid nao estava no cache, ainda assim permite refresh controlado se passou 30s
            if (agora.isBefore(jwksCacheExpiraEm.minusSeconds(JWKS_CACHE_SECONDS - 30L))) {
                return;
            }
        }
        try {
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(jwksUrl))
                .timeout(Duration.ofSeconds(8))
                .header("Accept", "application/json")
                .GET()
                .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                LOG.warnf("Falha ao buscar JWKS do Google (HTTP %d).", resp.statusCode());
                return;
            }
            JsonNode root = objectMapper.readTree(resp.body());
            JsonNode keys = root.path("keys");
            if (!keys.isArray()) {
                return;
            }
            Map<String, RSAPublicKey> novoMapa = new HashMap<>();
            KeyFactory kf = KeyFactory.getInstance("RSA");
            for (JsonNode k : keys) {
                if (!"RSA".equals(k.path("kty").asString(""))) {
                    continue;
                }
                String kid = k.path("kid").asString("");
                String nStr = k.path("n").asString("");
                String eStr = k.path("e").asString("");
                if (kid.isBlank() || nStr.isBlank() || eStr.isBlank()) {
                    continue;
                }
                BigInteger n = new BigInteger(1, Base64.getUrlDecoder().decode(nStr));
                BigInteger e = new BigInteger(1, Base64.getUrlDecoder().decode(eStr));
                RSAPublicKey pub = (RSAPublicKey) kf.generatePublic(new RSAPublicKeySpec(n, e));
                novoMapa.put(kid, pub);
            }
            if (!novoMapa.isEmpty()) {
                this.jwksCache = Map.copyOf(novoMapa);
                this.jwksCacheExpiraEm = agora.plusSeconds(JWKS_CACHE_SECONDS);
            }
        } catch (Exception ex) {
            LOG.errorf("Erro ao atualizar JWKS do Google (%s).", ex.getClass().getSimpleName());
        }
    }

    private static boolean valorReal(String v) {
        if (v == null || v.isBlank()) {
            return false;
        }
        String trimmed = v.trim();
        return !trimmed.startsWith("CHANGE_ME");
    }

    private static String urlEncode(String v) {
        return URLEncoder.encode(v, StandardCharsets.UTF_8);
    }
}
