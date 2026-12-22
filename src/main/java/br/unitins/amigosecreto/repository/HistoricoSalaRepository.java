package br.unitins.amigosecreto.repository;

import br.unitins.amigosecreto.model.HistoricoSala;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.OffsetDateTime;
import java.util.List;

@ApplicationScoped
public class HistoricoSalaRepository implements PanacheRepository<HistoricoSala> {

    public void marcarSubstituidasPorSalaOrigem(Long salaOrigemId) {
        update("substituida = true where salaOrigemId = ?1 and substituida = false", salaOrigemId);
    }

    public void marcarSalaExcluida(Long salaOrigemId, OffsetDateTime excluidaEm) {
        update(
            "salaExcluida = true, salaExcluidaEm = ?1 where salaOrigemId = ?2 and salaExcluida = false",
            excluidaEm,
            salaOrigemId
        );
    }

    public List<HistoricoSala> listarDoUsuarioPaginado(
        Long usuarioId,
        boolean incluirSubstituidas,
        int page,
        int pageSize
    ) {
        String jpql = incluirSubstituidas
            ? "SELECT DISTINCT h FROM HistoricoSala h JOIN h.participantes p WHERE p.usuarioId = :usuarioId ORDER BY h.dataSorteio DESC, h.id DESC"
            : "SELECT DISTINCT h FROM HistoricoSala h JOIN h.participantes p WHERE p.usuarioId = :usuarioId AND h.substituida = false ORDER BY h.dataSorteio DESC, h.id DESC";
        return getEntityManager()
            .createQuery(jpql, HistoricoSala.class)
            .setParameter("usuarioId", usuarioId)
            .setFirstResult(page * pageSize)
            .setMaxResults(pageSize)
            .getResultList();
    }

    public long contarDoUsuario(Long usuarioId, boolean incluirSubstituidas) {
        String jpql = incluirSubstituidas
            ? "SELECT COUNT(DISTINCT h.id) FROM HistoricoSala h JOIN h.participantes p WHERE p.usuarioId = :usuarioId"
            : "SELECT COUNT(DISTINCT h.id) FROM HistoricoSala h JOIN h.participantes p WHERE p.usuarioId = :usuarioId AND h.substituida = false";
        return getEntityManager()
            .createQuery(jpql, Long.class)
            .setParameter("usuarioId", usuarioId)
            .getSingleResult();
    }

    public List<HistoricoSala> listarPorSalaOrigem(Long salaOrigemId) {
        return list("salaOrigemId = ?1 order by rodada desc, id desc", salaOrigemId);
    }
}
