package br.unitins.amigosecreto.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unitins.amigosecreto.model.ConviteEmail;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.SorteioPar;
import br.unitins.amigosecreto.model.StatusSala;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.security.TokenHashUtil;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

@QuarkusTest
class SchemaMigrationRepositoryTest {

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    SalaRepository salaRepository;

    @Inject
    ConviteEmailRepository conviteEmailRepository;

    @Inject
    SorteioParRepository sorteioParRepository;

    @Test
    void deveAplicarConstraintsBancoParaAutotiroUnicidadeParcialEEmailCaseInsensitive() {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        Long u1Id = criarUsuario("kc-u1-" + sufixo, "Maria." + sufixo + "@familia.local", PapelUsuario.ADMIN);
        Long u2Id = criarUsuario("kc-u2-" + sufixo, "joao." + sufixo + "@familia.local", PapelUsuario.PARTICIPANTE);

        // 1. Unicidade case-insensitive de usuario.email
        assertThrows(Exception.class, () ->
            criarUsuario("kc-dup-" + sufixo, "MARIA." + sufixo + "@FAMILIA.LOCAL", PapelUsuario.PARTICIPANTE)
        );

        Long salaId = QuarkusTransaction.requiringNew().call(() -> {
            Sala s = new Sala();
            s.setNome("Natal " + sufixo);
            s.setCodigoConvite(TokenHashUtil.gerarCodigoConvite());
            s.setPrazoConfirmacao(OffsetDateTime.now(ZoneOffset.UTC).plusDays(5));
            s.setStatus(StatusSala.ABERTA);
            s.setCriadoPor(usuarioRepository.findById(u1Id));
            salaRepository.persist(s);
            return s.getId();
        });

        // 2. Unicidade case-insensitive de convite_email ativo na mesma sala
        QuarkusTransaction.requiringNew().run(() -> {
            ConviteEmail c = new ConviteEmail();
            c.setSala(salaRepository.findById(salaId));
            c.setEmail("Tio." + sufixo + "@familia.local");
            conviteEmailRepository.persist(c);
        });
        assertThrows(Exception.class, () -> QuarkusTransaction.requiringNew().run(() -> {
            ConviteEmail dup = new ConviteEmail();
            dup.setSala(salaRepository.findById(salaId));
            dup.setEmail("tio." + sufixo + "@FAMILIA.local");
            conviteEmailRepository.persist(dup);
        }));

        // 3. CHECK (sorteador_id <> sorteado_id)
        assertThrows(Exception.class, () -> QuarkusTransaction.requiringNew().run(() -> {
            SorteioPar auto = new SorteioPar();
            auto.setSala(salaRepository.findById(salaId));
            auto.setRodada(1);
            auto.setSorteador(usuarioRepository.findById(u1Id));
            auto.setSorteado(usuarioRepository.findById(u1Id));
            sorteioParRepository.persist(auto);
        }));

        // 4. Unicidade parcial em sorteio_par WHERE ativo = true + preservacao de historico de rodadas
        QuarkusTransaction.requiringNew().run(() -> {
            SorteioPar par = new SorteioPar();
            par.setSala(salaRepository.findById(salaId));
            par.setRodada(1);
            par.setSorteador(usuarioRepository.findById(u1Id));
            par.setSorteado(usuarioRepository.findById(u2Id));
            sorteioParRepository.persist(par);
        });

        // Segundo par ativo para o mesmo sorteador deve falhar no indice unico parcial
        assertThrows(Exception.class, () -> QuarkusTransaction.requiringNew().run(() -> {
            SorteioPar dupAtivo = new SorteioPar();
            dupAtivo.setSala(salaRepository.findById(salaId));
            dupAtivo.setRodada(2);
            dupAtivo.setSorteador(usuarioRepository.findById(u1Id));
            dupAtivo.setSorteado(usuarioRepository.findById(u2Id));
            sorteioParRepository.persist(dupAtivo);
        }));

        // Ao desativar rodada 1, rodada 2 ativa e permitida preservando historico
        QuarkusTransaction.requiringNew().run(() -> {
            sorteioParRepository.desativarAtivosPorSala(salaId);
            SorteioPar rodada2 = new SorteioPar();
            rodada2.setSala(salaRepository.findById(salaId));
            rodada2.setRodada(2);
            rodada2.setSorteador(usuarioRepository.findById(u1Id));
            rodada2.setSorteado(usuarioRepository.findById(u2Id));
            sorteioParRepository.persist(rodada2);
        });

        assertEquals(1, sorteioParRepository.listarPorSalaERodada(salaId, 1).size());
        assertEquals(1, sorteioParRepository.listarAtivosPorSala(salaId).size());
        assertTrue(sorteioParRepository.listarAtivosPorSala(salaId).get(0).getRodada() == 2);

        // 5. Migration V2: colunas de tutorial e acoes PROMOVER_ADMIN / REVOGAR_ADMIN na CHECK constraint
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u = usuarioRepository.findById(u1Id);
            u.setTutorialParticipanteConcluidoEm(OffsetDateTime.now(ZoneOffset.UTC));
            u.setTutorialAdminConcluidoEm(OffsetDateTime.now(ZoneOffset.UTC));

            br.unitins.amigosecreto.model.AuditoriaEvento ev1 = new br.unitins.amigosecreto.model.AuditoriaEvento();
            ev1.setUsuario(u);
            ev1.setAcao(br.unitins.amigosecreto.model.AcaoAuditoria.PROMOVER_ADMIN);
            ev1.setDetalhe("Teste V2");
            usuarioRepository.getEntityManager().persist(ev1);

            br.unitins.amigosecreto.model.AuditoriaEvento ev2 = new br.unitins.amigosecreto.model.AuditoriaEvento();
            ev2.setUsuario(u);
            ev2.setAcao(br.unitins.amigosecreto.model.AcaoAuditoria.REVOGAR_ADMIN);
            ev2.setDetalhe("Teste V2");
            usuarioRepository.getEntityManager().persist(ev2);
        });
    }

    private Long criarUsuario(String kcId, String email, PapelUsuario papel) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Usuario u = new Usuario();
            u.setKeycloakId(kcId);
            u.setNomeCompleto("Teste " + kcId);
            u.setEmail(email);
            u.setPapel(papel);
            usuarioRepository.persist(u);
            return u.getId();
        });
    }
}
