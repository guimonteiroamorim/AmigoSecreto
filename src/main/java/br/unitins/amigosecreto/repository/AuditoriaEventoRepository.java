package br.unitins.amigosecreto.repository;

import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.AuditoriaEvento;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class AuditoriaEventoRepository implements PanacheRepository<AuditoriaEvento> {

    public List<AuditoriaEvento> listarPorSala(Long salaId, int page, int pageSize) {
        return find("sala.id = ?1 and ativo = true", Sort.descending("ocorridoEm"), salaId)
            .page(Page.of(page, pageSize))
            .list();
    }

    public List<AuditoriaEvento> listarFiltrado(Long salaId, AcaoAuditoria acao, int page, int pageSize) {
        StringBuilder jpql = new StringBuilder(
            "SELECT ae FROM AuditoriaEvento ae LEFT JOIN FETCH ae.usuario LEFT JOIN FETCH ae.sala WHERE ae.ativo = true"
        );
        Map<String, Object> params = new HashMap<>();
        if (salaId != null) {
            jpql.append(" AND ae.sala.id = :salaId");
            params.put("salaId", salaId);
        }
        if (acao != null) {
            jpql.append(" AND ae.acao = :acao");
            params.put("acao", acao);
        }
        jpql.append(" ORDER BY ae.ocorridoEm DESC, ae.id DESC");

        var query = getEntityManager().createQuery(jpql.toString(), AuditoriaEvento.class);
        params.forEach(query::setParameter);
        return query.setFirstResult(page * pageSize).setMaxResults(pageSize).getResultList();
    }

    public long contarFiltrado(Long salaId, AcaoAuditoria acao) {
        StringBuilder jpql = new StringBuilder("SELECT COUNT(ae) FROM AuditoriaEvento ae WHERE ae.ativo = true");
        Map<String, Object> params = new HashMap<>();
        if (salaId != null) {
            jpql.append(" AND ae.sala.id = :salaId");
            params.put("salaId", salaId);
        }
        if (acao != null) {
            jpql.append(" AND ae.acao = :acao");
            params.put("acao", acao);
        }
        var query = getEntityManager().createQuery(jpql.toString(), Long.class);
        params.forEach(query::setParameter);
        return query.getSingleResult();
    }
}
