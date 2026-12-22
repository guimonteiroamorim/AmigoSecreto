package br.unitins.amigosecreto.repository;

import br.unitins.amigosecreto.model.ParticipacaoSala;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class ParticipacaoSalaRepository implements PanacheRepository<ParticipacaoSala> {

    public Optional<ParticipacaoSala> findBySalaEUsuario(Long salaId, Long usuarioId) {
        return find("sala.id = ?1 and usuario.id = ?2", salaId, usuarioId).firstResultOptional();
    }

    public Optional<ParticipacaoSala> findAtivaBySalaEUsuario(Long salaId, Long usuarioId) {
        return find("sala.id = ?1 and usuario.id = ?2 and ativo = true and usuario.ativo = true", salaId, usuarioId)
            .firstResultOptional();
    }

    public boolean existsAtivaBySalaEUsuario(Long salaId, Long usuarioId) {
        return count("sala.id = ?1 and usuario.id = ?2 and ativo = true and usuario.ativo = true", salaId, usuarioId) > 0;
    }

    public boolean isAdminDaSala(Long salaId, Long usuarioId) {
        return count(
            "sala.id = ?1 and usuario.id = ?2 and ativo = true and usuario.ativo = true and papelSala = ?3",
            salaId,
            usuarioId,
            br.unitins.amigosecreto.model.PapelSala.ADMIN_SALA
        ) > 0;
    }

    public List<ParticipacaoSala> listarAtivasPorSala(Long salaId) {
        return getEntityManager()
            .createQuery(
                """
                SELECT ps FROM ParticipacaoSala ps
                JOIN FETCH ps.usuario u
                WHERE ps.sala.id = :salaId
                  AND ps.ativo = true
                  AND u.ativo = true
                ORDER BY lower(u.nomeCompleto) ASC
                """,
                ParticipacaoSala.class
            )
            .setParameter("salaId", salaId)
            .getResultList();
    }

    public List<ParticipacaoSala> listarConfirmadosAtivosPorSala(Long salaId) {
        return getEntityManager()
            .createQuery(
                """
                SELECT ps FROM ParticipacaoSala ps
                JOIN FETCH ps.usuario u
                WHERE ps.sala.id = :salaId
                  AND ps.ativo = true
                  AND ps.confirmado = true
                  AND u.ativo = true
                ORDER BY u.id ASC
                """,
                ParticipacaoSala.class
            )
            .setParameter("salaId", salaId)
            .getResultList();
    }

    public List<ParticipacaoSala> listarNaoConfirmadosAtivosPorSala(Long salaId) {
        return getEntityManager()
            .createQuery(
                """
                SELECT ps FROM ParticipacaoSala ps
                JOIN FETCH ps.usuario u
                WHERE ps.sala.id = :salaId
                  AND ps.ativo = true
                  AND ps.confirmado = false
                  AND u.ativo = true
                ORDER BY lower(u.nomeCompleto) ASC
                """,
                ParticipacaoSala.class
            )
            .setParameter("salaId", salaId)
            .getResultList();
    }

    public long contarConfirmadosAtivosPorSala(Long salaId) {
        return count("sala.id = ?1 and ativo = true and confirmado = true and usuario.ativo = true", salaId);
    }

    public long contarPendentesAtivosPorSala(Long salaId) {
        return count("sala.id = ?1 and ativo = true and confirmado = false and usuario.ativo = true", salaId);
    }

    public boolean compartilhamSalaAtiva(Long usuarioA, Long usuarioB) {
        Long total = getEntityManager()
            .createQuery(
                """
                SELECT COUNT(ps1) FROM ParticipacaoSala ps1
                WHERE ps1.ativo = true
                  AND ps1.sala.ativo = true
                  AND ps1.usuario.id = :u1
                  AND EXISTS (
                      SELECT 1 FROM ParticipacaoSala ps2
                      WHERE ps2.sala.id = ps1.sala.id
                        AND ps2.usuario.id = :u2
                        AND ps2.ativo = true
                  )
                """,
                Long.class
            )
            .setParameter("u1", usuarioA)
            .setParameter("u2", usuarioB)
            .getSingleResult();
        return total != null && total > 0;
    }

    public List<String> listarNomesSalasEmComum(Long usuarioA, Long usuarioB) {
        return getEntityManager()
            .createQuery(
                """
                SELECT DISTINCT ps1.sala.nome FROM ParticipacaoSala ps1
                WHERE ps1.ativo = true
                  AND ps1.sala.ativo = true
                  AND ps1.usuario.id = :u1
                  AND EXISTS (
                      SELECT 1 FROM ParticipacaoSala ps2
                      WHERE ps2.sala.id = ps1.sala.id
                        AND ps2.usuario.id = :u2
                        AND ps2.ativo = true
                  )
                ORDER BY ps1.sala.nome ASC
                """,
                String.class
            )
            .setParameter("u1", usuarioA)
            .setParameter("u2", usuarioB)
            .getResultList();
    }

    public List<String> listarNomesSalasEmComumOrganizadasPor(Long solicitanteId, Long alvoUsuarioId) {
        return getEntityManager()
            .createQuery(
                """
                SELECT DISTINCT ps1.sala.nome FROM ParticipacaoSala ps1
                WHERE ps1.ativo = true
                  AND ps1.sala.ativo = true
                  AND ps1.usuario.id = :solicitanteId
                  AND EXISTS (
                      SELECT 1 FROM ParticipacaoSala ps2
                      WHERE ps2.sala.id = ps1.sala.id
                        AND ps2.usuario.id = :alvoId
                        AND ps2.ativo = true
                        AND (ps2.papelSala = :papelAdminSala OR ps1.sala.criadoPor.id = :alvoId)
                  )
                ORDER BY ps1.sala.nome ASC
                """,
                String.class
            )
            .setParameter("solicitanteId", solicitanteId)
            .setParameter("alvoId", alvoUsuarioId)
            .setParameter("papelAdminSala", br.unitins.amigosecreto.model.PapelSala.ADMIN_SALA)
            .getResultList();
    }

    public List<Long> listarOrganizadorIdsDaSala(Long salaId) {
        return getEntityManager()
            .createQuery(
                """
                SELECT DISTINCT ps.usuario.id FROM ParticipacaoSala ps
                WHERE ps.sala.id = :salaId
                  AND ps.ativo = true
                  AND ps.usuario.ativo = true
                  AND (ps.papelSala = :papelAdminSala OR ps.sala.criadoPor.id = ps.usuario.id)
                """,
                Long.class
            )
            .setParameter("salaId", salaId)
            .setParameter("papelAdminSala", br.unitins.amigosecreto.model.PapelSala.ADMIN_SALA)
            .getResultList();
    }

    public List<ParticipacaoSala> listarAtivasPorUsuarios(List<Long> usuarioIds) {
        if (usuarioIds == null || usuarioIds.isEmpty()) {
            return List.of();
        }
        return getEntityManager()
            .createQuery(
                """
                SELECT ps FROM ParticipacaoSala ps
                JOIN FETCH ps.sala s
                WHERE ps.ativo = true
                  AND s.ativo = true
                  AND ps.usuario.id IN :ids
                ORDER BY s.nome ASC
                """,
                ParticipacaoSala.class
            )
            .setParameter("ids", usuarioIds)
            .getResultList();
    }
}
