package br.unitins.amigosecreto.repository;

import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.StatusSala;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class SalaRepository implements PanacheRepository<Sala> {

    public Optional<Sala> findAtivaById(Long id) {
        return find("id = ?1 and ativo = true", id).firstResultOptional();
    }

    public Optional<Sala> findAtivaByIdComLock(Long id) {
        Sala sala = findById(id, LockModeType.PESSIMISTIC_WRITE);
        if (sala == null || !sala.isAtivo()) {
            return Optional.empty();
        }
        return Optional.of(sala);
    }

    public Optional<Sala> findByCodigoConvite(String codigoConvite) {
        return find("codigoConvite = ?1 and ativo = true", codigoConvite).firstResultOptional();
    }

    public List<Sala> listarTodasAtivasPaginado(int page, int pageSize) {
        return find("ativo = true", Sort.descending("dataCadastro"))
            .page(Page.of(page, pageSize))
            .list();
    }

    public long contarTodasAtivas() {
        return count("ativo = true");
    }

    public List<Sala> listarDoUsuarioPaginado(Long usuarioId, int page, int pageSize) {
        return getEntityManager()
            .createQuery(
                """
                SELECT s FROM Sala s
                WHERE s.ativo = true
                  AND EXISTS (
                      SELECT 1 FROM ParticipacaoSala ps
                      WHERE ps.sala.id = s.id
                        AND ps.usuario.id = :usuarioId
                        AND ps.ativo = true
                  )
                ORDER BY s.dataCadastro DESC
                """,
                Sala.class
            )
            .setParameter("usuarioId", usuarioId)
            .setFirstResult(page * pageSize)
            .setMaxResults(pageSize)
            .getResultList();
    }

    public long contarDoUsuario(Long usuarioId) {
        return getEntityManager()
            .createQuery(
                """
                SELECT COUNT(s) FROM Sala s
                WHERE s.ativo = true
                  AND EXISTS (
                      SELECT 1 FROM ParticipacaoSala ps
                      WHERE ps.sala.id = s.id
                        AND ps.usuario.id = :usuarioId
                        AND ps.ativo = true
                  )
                """,
                Long.class
            )
            .setParameter("usuarioId", usuarioId)
            .getSingleResult();
    }

    public List<Sala> listarAbertasComPrazoVencido(OffsetDateTime agora) {
        return list("ativo = true and status = ?1 and prazoConfirmacao <= ?2", StatusSala.ABERTA, agora);
    }

    public List<Sala> listarAbertasComPrazoFuturo(OffsetDateTime agora) {
        return list("ativo = true and status = ?1 and prazoConfirmacao > ?2", StatusSala.ABERTA, agora);
    }

    public List<Sala> listarSalasTesteDoAdmin(Long adminId) {
        return list("ativo = true and modoTeste = true and criadoPor.id = ?1", Sort.descending("dataCadastro"), adminId);
    }

    public List<Sala> listarTodasAtivasOrdenadas() {
        return list("ativo = true", Sort.descending("dataCadastro"));
    }
}
