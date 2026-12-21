package br.unitins.amigosecreto.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import br.unitins.amigosecreto.exception.UnsupportedMediaException;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.ParticipacaoSala;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusSala;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.TokenHashUtil;
import br.unitins.amigosecreto.service.ArmazenamentoFotoService;
import br.unitins.amigosecreto.service.ValidadorImagem;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.inject.Inject;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class PortfolioUploadIntegrationTest {

    private static final String MEMBRO_KC = "kc-membro-port";
    private static final String EXTERNO_KC = "kc-externo-port";

    @InjectMock
    ArmazenamentoFotoService armazenamentoFotoService;

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    SalaRepository salaRepository;

    private Long salaId;
    private Long membroId;

    @BeforeEach
    void setup() {
        membroId = garantirUsuario(MEMBRO_KC, "Membro Familia", "membro.port@familia.local", PapelUsuario.PARTICIPANTE);
        garantirUsuario(EXTERNO_KC, "Fora Da Sala", "externo.port@familia.local", PapelUsuario.PARTICIPANTE);

        salaId = QuarkusTransaction.requiringNew().call(() -> {
            Sala s = new Sala();
            s.setNome("Sala Portfolio");
            s.setCodigoConvite(TokenHashUtil.gerarCodigoConvite());
            s.setPrazoConfirmacao(OffsetDateTime.now(ZoneOffset.UTC).plusDays(5));
            s.setStatus(StatusSala.ABERTA);
            s.setCriadoPor(usuarioRepository.findById(membroId));
            salaRepository.persist(s);

            ParticipacaoSala ps = new ParticipacaoSala();
            ps.setSala(s);
            ps.setUsuario(usuarioRepository.findById(membroId));
            ps.setConfirmado(true);
            salaRepository.getEntityManager().persist(ps);
            return s.getId();
        });
    }

    @Test
    @TestSecurity(user = MEMBRO_KC, roles = "PARTICIPANTE")
    void deveValidarUploadDownloadENaoExporEmailNoPortfolio() {
        byte[] pngBytes = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};

        when(armazenamentoFotoService.uploadFoto(any(byte[].class), any())).thenAnswer(inv -> {
            byte[] content = inv.getArgument(0);
            String ct = inv.getArgument(1);
            ValidadorImagem.ImagemValidada validada = ValidadorImagem.validar(content, ct, 5L * 1024 * 1024);
            return new ArmazenamentoFotoService.ResultadoUploadFoto("portfolios/uuid-teste.png", validada.contentTypeReal());
        });
        when(armazenamentoFotoService.baixarFoto(anyString(), any())).thenReturn(
            new ArmazenamentoFotoService.ConteudoFoto(pngBytes, "image/png")
        );

        // 1. Upload PNG valido -> 200
        given()
            .multiPart("arquivo", "foto.png", pngBytes, "image/png")
            .when()
            .post("/api/portfolio/meu/foto")
            .then()
            .statusCode(200)
            .body("possuiFoto", equalTo(true));

        // 2. Download autenticado com X-Content-Type-Options: nosniff
        given()
            .when()
            .get("/api/salas/{salaId}/portfolios/{uid}/foto", salaId, membroId)
            .then()
            .statusCode(200)
            .header("X-Content-Type-Options", equalTo("nosniff"))
            .contentType("image/png");

        // 3. Rejeicao de arquivo HTML disfarcado de JPEG -> 415 RFC 7807
        byte[] fakeJpg = "<html><body>malware</body></html>".getBytes(StandardCharsets.UTF_8);
        given()
            .multiPart("arquivo", "malicioso.jpg", fakeJpg, "image/jpeg")
            .when()
            .post("/api/portfolio/meu/foto")
            .then()
            .statusCode(415)
            .contentType(containsString("application/problem+json"));

        // 4. Listagem de portfolios na sala NAO expoe email nem keycloakId
        given()
            .when()
            .get("/api/salas/{salaId}/portfolios", salaId)
            .then()
            .statusCode(200)
            .body(not(containsString("membro.port@familia.local")))
            .body(not(containsString(MEMBRO_KC)));
    }

    @Test
    @TestSecurity(user = EXTERNO_KC, roles = "PARTICIPANTE")
    void usuarioForaDaSalaNaoPodeVerPortfoliosNemBaixarFoto() {
        given()
            .when()
            .get("/api/salas/{salaId}/portfolios", salaId)
            .then()
            .statusCode(403)
            .contentType(containsString("application/problem+json"));

        given()
            .when()
            .get("/api/salas/{salaId}/portfolios/{uid}", salaId, membroId)
            .then()
            .statusCode(403);
    }

    private Long garantirUsuario(String kcId, String nome, String email, PapelUsuario papel) {
        return QuarkusTransaction.requiringNew().call(() ->
            usuarioRepository.findByKeycloakId(kcId)
                .map(Usuario::getId)
                .orElseGet(() -> {
                    Usuario u = new Usuario();
                    u.setKeycloakId(kcId);
                    u.setNomeCompleto(nome);
                    u.setEmail(email);
                    u.setPapel(papel);
                    usuarioRepository.persist(u);

                    Portfolio p = new Portfolio();
                    p.setUsuario(u);
                    p.setNomeExibicao(nome);
                    portfolioRepository.persist(p);
                    return u.getId();
                })
        );
    }
}
