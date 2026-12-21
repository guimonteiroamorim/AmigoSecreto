package br.unitins.amigosecreto.repository;

import br.unitins.amigosecreto.model.Portfolio;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@ApplicationScoped
public class PortfolioRepository implements PanacheRepository<Portfolio> {

    public Optional<Portfolio> findByUsuarioId(Long usuarioId) {
        return find("usuario.id = ?1 and ativo = true", usuarioId).firstResultOptional();
    }

    public List<Portfolio> listarDaSalaPaginado(Long salaId, String busca, int page, int pageSize) {
        if (busca == null || busca.isBlank()) {
            return getEntityManager()
                .createQuery(
                    """
                    SELECT p FROM Portfolio p
                    JOIN FETCH p.usuario u
                    WHERE p.ativo = true
                      AND u.ativo = true
                      AND EXISTS (
                          SELECT 1 FROM ParticipacaoSala ps
                          WHERE ps.sala.id = :salaId
                            AND ps.usuario.id = u.id
                            AND ps.ativo = true
                      )
                    ORDER BY lower(p.nomeExibicao) ASC
                    """,
                    Portfolio.class
                )
                .setParameter("salaId", salaId)
                .setFirstResult(page * pageSize)
                .setMaxResults(pageSize)
                .getResultList();
        }
        String termo = "%" + busca.trim().toLowerCase(Locale.ROOT) + "%";
        return getEntityManager()
            .createQuery(
                """
                SELECT p FROM Portfolio p
                JOIN FETCH p.usuario u
                WHERE p.ativo = true
                  AND u.ativo = true
                  AND lower(p.nomeExibicao) LIKE :termo
                  AND EXISTS (
                      SELECT 1 FROM ParticipacaoSala ps
                      WHERE ps.sala.id = :salaId
                        AND ps.usuario.id = u.id
                        AND ps.ativo = true
                  )
                ORDER BY lower(p.nomeExibicao) ASC
                """,
                Portfolio.class
            )
            .setParameter("salaId", salaId)
            .setParameter("termo", termo)
            .setFirstResult(page * pageSize)
            .setMaxResults(pageSize)
            .getResultList();
    }

    public long contarDaSala(Long salaId, String busca) {
        if (busca == null || busca.isBlank()) {
            return getEntityManager()
                .createQuery(
                    """
                    SELECT COUNT(p) FROM Portfolio p
                    JOIN p.usuario u
                    WHERE p.ativo = true
                      AND u.ativo = true
                      AND EXISTS (
                          SELECT 1 FROM ParticipacaoSala ps
                          WHERE ps.sala.id = :salaId
                            AND ps.usuario.id = u.id
                            AND ps.ativo = true
                      )
                    """,
                    Long.class
                )
                .setParameter("salaId", salaId)
                .getSingleResult();
        }
        String termo = "%" + busca.trim().toLowerCase(Locale.ROOT) + "%";
        return getEntityManager()
            .createQuery(
                """
                SELECT COUNT(p) FROM Portfolio p
                JOIN p.usuario u
                WHERE p.ativo = true
                  AND u.ativo = true
                  AND lower(p.nomeExibicao) LIKE :termo
                  AND EXISTS (
                      SELECT 1 FROM ParticipacaoSala ps
                      WHERE ps.sala.id = :salaId
                        AND ps.usuario.id = u.id
                        AND ps.ativo = true
                  )
                """,
                Long.class
            )
            .setParameter("salaId", salaId)
            .setParameter("termo", termo)
            .getSingleResult();
    }

    /**
     * Lista perfis distintos de todos os usuarios que compartilham ao menos uma sala ativa
     * com o solicitante (deduplicados entre salas).
     */
    public List<Portfolio> listarFamiliaDoUsuarioPaginado(Long solicitanteId, String busca, int page, int pageSize) {
        boolean temBusca = busca != null && !busca.isBlank();
        String jpql = """
            SELECT p FROM Portfolio p
            JOIN FETCH p.usuario u
            WHERE p.ativo = true
              AND u.ativo = true
              AND EXISTS (
                  SELECT 1 FROM ParticipacaoSala ps1
                  WHERE ps1.usuario.id = :solicitanteId
                    AND ps1.ativo = true
                    AND ps1.sala.ativo = true
                    AND EXISTS (
                        SELECT 1 FROM ParticipacaoSala ps2
                        WHERE ps2.sala.id = ps1.sala.id
                          AND ps2.usuario.id = u.id
                          AND ps2.ativo = true
                    )
              )
            """
            + (temBusca ? " AND lower(p.nomeExibicao) LIKE :termo " : "")
            + " ORDER BY lower(p.nomeExibicao) ASC";

        var q = getEntityManager().createQuery(jpql, Portfolio.class)
            .setParameter("solicitanteId", solicitanteId);
        if (temBusca) {
            q.setParameter("termo", "%" + busca.trim().toLowerCase(Locale.ROOT) + "%");
        }
        return q.setFirstResult(page * pageSize).setMaxResults(pageSize).getResultList();
    }

    public long contarFamiliaDoUsuario(Long solicitanteId, String busca) {
        boolean temBusca = busca != null && !busca.isBlank();
        String jpql = """
            SELECT COUNT(p) FROM Portfolio p
            JOIN p.usuario u
            WHERE p.ativo = true
              AND u.ativo = true
              AND EXISTS (
                  SELECT 1 FROM ParticipacaoSala ps1
                  WHERE ps1.usuario.id = :solicitanteId
                    AND ps1.ativo = true
                    AND ps1.sala.ativo = true
                    AND EXISTS (
                        SELECT 1 FROM ParticipacaoSala ps2
                        WHERE ps2.sala.id = ps1.sala.id
                          AND ps2.usuario.id = u.id
                          AND ps2.ativo = true
                    )
              )
            """
            + (temBusca ? " AND lower(p.nomeExibicao) LIKE :termo " : "");

        var q = getEntityManager().createQuery(jpql, Long.class)
            .setParameter("solicitanteId", solicitanteId);
        if (temBusca) {
            q.setParameter("termo", "%" + busca.trim().toLowerCase(Locale.ROOT) + "%");
        }
        return q.getSingleResult();
    }
}
