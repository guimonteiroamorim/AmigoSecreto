package br.unitins.amigosecreto.repository;

import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Usuario;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@ApplicationScoped
public class UsuarioRepository implements PanacheRepository<Usuario> {

    public Optional<Usuario> findByKeycloakId(String keycloakId) {
        return find("keycloakId = ?1", keycloakId).firstResultOptional();
    }

    public Optional<Usuario> findByGoogleSub(String googleSub) {
        if (googleSub == null || googleSub.isBlank()) {
            return Optional.empty();
        }
        return find("googleSub = ?1", googleSub.trim()).firstResultOptional();
    }

    public Optional<Usuario> findByEmailIgnoreCase(String email) {
        if (email == null) {
            return Optional.empty();
        }
        return find("lower(email) = ?1", email.trim().toLowerCase(Locale.ROOT)).firstResultOptional();
    }

    public Optional<Usuario> findAtivoById(Long id) {
        return find("id = ?1 and ativo = true", id).firstResultOptional();
    }

    public List<Usuario> listarAdminsAtivos() {
        return list("papel = ?1 and ativo = true", PapelUsuario.ADMIN);
    }

    public long contarAdminsAtivos() {
        return count("papel = ?1 and ativo = true", PapelUsuario.ADMIN);
    }

    public List<Usuario> listarPaginado(String busca, int page, int pageSize) {
        if (busca == null || busca.isBlank()) {
            return findAll(Sort.ascending("nomeCompleto"))
                .page(Page.of(page, pageSize))
                .list();
        }
        String termo = "%" + busca.trim().toLowerCase(Locale.ROOT) + "%";
        return find("lower(nomeCompleto) like ?1 or lower(email) like ?1", Sort.ascending("nomeCompleto"), termo)
            .page(Page.of(page, pageSize))
            .list();
    }

    public long contar(String busca) {
        if (busca == null || busca.isBlank()) {
            return count();
        }
        String termo = "%" + busca.trim().toLowerCase(Locale.ROOT) + "%";
        return count("lower(nomeCompleto) like ?1 or lower(email) like ?1", termo);
    }

    public List<Usuario> listarAdminFiltrado(
        Long salaId,
        PapelUsuario papel,
        Boolean ativo,
        boolean incluirTestes,
        String busca,
        int page,
        int pageSize
    ) {
        return listarAdminFiltrado(salaId, papel, ativo, incluirTestes, false, busca, page, pageSize);
    }

    public List<Usuario> listarAdminFiltrado(
        Long salaId,
        PapelUsuario papel,
        Boolean ativo,
        boolean incluirTestes,
        boolean somenteOrganizadores,
        String busca,
        int page,
        int pageSize
    ) {
        StringBuilder jpql = new StringBuilder("SELECT u FROM Usuario u WHERE 1=1");
        var params = new java.util.HashMap<String, Object>();
        aplicarFiltrosAdmin(jpql, params, salaId, papel, ativo, incluirTestes, somenteOrganizadores, busca);
        jpql.append(" ORDER BY lower(u.nomeCompleto) ASC");

        var q = getEntityManager().createQuery(jpql.toString(), Usuario.class);
        params.forEach(q::setParameter);
        return q.setFirstResult(page * pageSize).setMaxResults(pageSize).getResultList();
    }

    public long contarAdminFiltrado(
        Long salaId,
        PapelUsuario papel,
        Boolean ativo,
        boolean incluirTestes,
        String busca
    ) {
        return contarAdminFiltrado(salaId, papel, ativo, incluirTestes, false, busca);
    }

    public long contarAdminFiltrado(
        Long salaId,
        PapelUsuario papel,
        Boolean ativo,
        boolean incluirTestes,
        boolean somenteOrganizadores,
        String busca
    ) {
        StringBuilder jpql = new StringBuilder("SELECT COUNT(u) FROM Usuario u WHERE 1=1");
        var params = new java.util.HashMap<String, Object>();
        aplicarFiltrosAdmin(jpql, params, salaId, papel, ativo, incluirTestes, somenteOrganizadores, busca);

        var q = getEntityManager().createQuery(jpql.toString(), Long.class);
        params.forEach(q::setParameter);
        return q.getSingleResult();
    }

    private void aplicarFiltrosAdmin(
        StringBuilder jpql,
        java.util.Map<String, Object> params,
        Long salaId,
        PapelUsuario papel,
        Boolean ativo,
        boolean incluirTestes,
        boolean somenteOrganizadores,
        String busca
    ) {
        if (!incluirTestes) {
            jpql.append(" AND u.contaTeste = false");
        }
        if (papel != null) {
            jpql.append(" AND u.papel = :papel");
            params.put("papel", papel);
        }
        if (ativo != null) {
            jpql.append(" AND u.ativo = :ativo");
            params.put("ativo", ativo);
        }
        if (busca != null && !busca.isBlank()) {
            jpql.append(" AND (lower(u.nomeCompleto) LIKE :termo OR lower(u.email) LIKE :termo)");
            params.put("termo", "%" + busca.trim().toLowerCase(Locale.ROOT) + "%");
        }
        if (salaId != null) {
            jpql.append(" AND EXISTS (SELECT 1 FROM ParticipacaoSala ps WHERE ps.sala.id = :salaId AND ps.usuario.id = u.id AND ps.ativo = true)");
            params.put("salaId", salaId);
        }
        if (somenteOrganizadores) {
            if (salaId != null) {
                jpql.append(" AND EXISTS (SELECT 1 FROM ParticipacaoSala psOrg WHERE psOrg.sala.id = :salaId AND psOrg.usuario.id = u.id AND psOrg.ativo = true AND psOrg.sala.ativo = true AND (psOrg.papelSala = :papelAdminSala OR psOrg.sala.criadoPor.id = u.id))");
            } else {
                jpql.append(" AND EXISTS (SELECT 1 FROM ParticipacaoSala psOrg WHERE psOrg.usuario.id = u.id AND psOrg.ativo = true AND psOrg.sala.ativo = true AND (psOrg.papelSala = :papelAdminSala OR psOrg.sala.criadoPor.id = u.id))");
            }
            params.put("papelAdminSala", br.unitins.amigosecreto.model.PapelSala.ADMIN_SALA);
        }
    }
}
