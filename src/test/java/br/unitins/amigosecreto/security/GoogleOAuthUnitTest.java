package br.unitins.amigosecreto.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unitins.amigosecreto.exception.ForbiddenOperationException;
import br.unitins.amigosecreto.exception.UnauthorizedOperationException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class GoogleOAuthUnitTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String CLIENT_ID = "123456-test.apps.googleusercontent.com";
    private static final String KID = "google-test-kid-1";

    private static KeyPair keyPair;
    private static KeyPair otherKeyPair;

    @BeforeAll
    static void gerarChavesRsa() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        keyPair = gen.generateKeyPair();
        otherKeyPair = gen.generateKeyPair();
    }

    @Test
    void deveValidarIdTokenGoogleAssinadoComRs256EClaimsValidas() throws Exception {
        Instant agora = Instant.now();
        String jwt = assinarJwt(
            keyPair,
            KID,
            Map.of(
                "iss", "https://accounts.google.com",
                "aud", CLIENT_ID,
                "exp", agora.plusSeconds(300).getEpochSecond(),
                "sub", "google-sub-12345",
                "email", "Maria.Silva@gmail.com",
                "email_verified", true,
                "name", "Maria Silva"
            )
        );

        GoogleClaims claims = GoogleOAuthGatewayImpl.validarIdToken(
            jwt,
            CLIENT_ID,
            k -> KID.equals(k) ? (RSAPublicKey) keyPair.getPublic() : null,
            agora,
            MAPPER
        );

        assertEquals("google-sub-12345", claims.sub());
        assertEquals("maria.silva@gmail.com", claims.email());
        assertEquals("Maria Silva", claims.nomeCompleto());
        assertTrue(claims.emailVerified());
    }

    @Test
    void deveRejeitarIdTokenComAudInvalidoIssInvalidoExpiradoAssinaturaInvalidaOuEmailNaoVerificado() throws Exception {
        Instant agora = Instant.now();

        // aud diferente
        String audInvalido = assinarJwt(
            keyPair,
            KID,
            Map.of(
                "iss", "https://accounts.google.com",
                "aud", "outro-client-id.apps.googleusercontent.com",
                "exp", agora.plusSeconds(300).getEpochSecond(),
                "sub", "sub-1",
                "email", "a@gmail.com",
                "email_verified", true
            )
        );
        assertThrows(UnauthorizedOperationException.class, () ->
            GoogleOAuthGatewayImpl.validarIdToken(audInvalido, CLIENT_ID, k -> (RSAPublicKey) keyPair.getPublic(), agora, MAPPER)
        );

        // iss invalido
        String issInvalido = assinarJwt(
            keyPair,
            KID,
            Map.of(
                "iss", "https://evil.example.com",
                "aud", CLIENT_ID,
                "exp", agora.plusSeconds(300).getEpochSecond(),
                "sub", "sub-1",
                "email", "a@gmail.com",
                "email_verified", true
            )
        );
        assertThrows(UnauthorizedOperationException.class, () ->
            GoogleOAuthGatewayImpl.validarIdToken(issInvalido, CLIENT_ID, k -> (RSAPublicKey) keyPair.getPublic(), agora, MAPPER)
        );

        // expirado
        String expirado = assinarJwt(
            keyPair,
            KID,
            Map.of(
                "iss", "https://accounts.google.com",
                "aud", CLIENT_ID,
                "exp", agora.minusSeconds(120).getEpochSecond(),
                "sub", "sub-1",
                "email", "a@gmail.com",
                "email_verified", true
            )
        );
        assertThrows(UnauthorizedOperationException.class, () ->
            GoogleOAuthGatewayImpl.validarIdToken(expirado, CLIENT_ID, k -> (RSAPublicKey) keyPair.getPublic(), agora, MAPPER)
        );

        // assinatura de outra chave privada
        String assinaturaInvalida = assinarJwt(
            otherKeyPair,
            KID,
            Map.of(
                "iss", "https://accounts.google.com",
                "aud", CLIENT_ID,
                "exp", agora.plusSeconds(300).getEpochSecond(),
                "sub", "sub-1",
                "email", "a@gmail.com",
                "email_verified", true
            )
        );
        assertThrows(UnauthorizedOperationException.class, () ->
            GoogleOAuthGatewayImpl.validarIdToken(assinaturaInvalida, CLIENT_ID, k -> (RSAPublicKey) keyPair.getPublic(), agora, MAPPER)
        );

        // email_verified = false -> 403 Forbidden
        String emailNaoVerificado = assinarJwt(
            keyPair,
            KID,
            Map.of(
                "iss", "https://accounts.google.com",
                "aud", CLIENT_ID,
                "exp", agora.plusSeconds(300).getEpochSecond(),
                "sub", "sub-1",
                "email", "a@gmail.com",
                "email_verified", false
            )
        );
        assertThrows(ForbiddenOperationException.class, () ->
            GoogleOAuthGatewayImpl.validarIdToken(emailNaoVerificado, CLIENT_ID, k -> (RSAPublicKey) keyPair.getPublic(), agora, MAPPER)
        );
    }

    @Test
    void stateStoreDeveSerDeUsoUnicoValidarHashEExpirar() {
        GoogleOAuthStateStore store = new GoogleOAuthStateStore();
        Instant agora = Instant.now();

        GoogleOAuthStateStore.GeneratedState g1 = store.gerar(agora);
        assertFalse(store.consumirEValidar(g1.state(), "hash-errado", agora.plusSeconds(5)));

        GoogleOAuthStateStore.GeneratedState g2 = store.gerar(agora);
        assertTrue(store.consumirEValidar(g2.state(), g2.cookieHash(), agora.plusSeconds(10)));
        // Replay do mesmo state deve falhar
        assertFalse(store.consumirEValidar(g2.state(), g2.cookieHash(), agora.plusSeconds(11)));

        // Expirado apos 10 min
        GoogleOAuthStateStore.GeneratedState g3 = store.gerar(agora);
        assertFalse(store.consumirEValidar(g3.state(), g3.cookieHash(), agora.plusSeconds(700)));
    }

    private static String assinarJwt(KeyPair kp, String kid, Map<String, Object> payloadMap) throws Exception {
        String headerJson = MAPPER.writeValueAsString(Map.of("alg", "RS256", "typ", "JWT", "kid", kid));
        String payloadJson = MAPPER.writeValueAsString(payloadMap);
        Base64.Encoder urlEnc = Base64.getUrlEncoder().withoutPadding();
        String headerB64 = urlEnc.encodeToString(headerJson.getBytes(StandardCharsets.UTF_8));
        String payloadB64 = urlEnc.encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));
        String signingInput = headerB64 + "." + payloadB64;

        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(kp.getPrivate());
        sig.update(signingInput.getBytes(StandardCharsets.US_ASCII));
        String sigB64 = urlEnc.encodeToString(sig.sign());
        return signingInput + "." + sigB64;
    }
}
