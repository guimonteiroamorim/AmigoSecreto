package br.unitins.amigosecreto.repository;

import br.unitins.amigosecreto.model.ConviteEmail;
import br.unitins.amigosecreto.model.StatusConvite;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@ApplicationScoped
public class ConviteEmailRepository implements PanacheRepository<ConviteEmail> {

    public Optional<ConviteEmail> findAtivoBySalaEEmail(Long salaId, String email) {
        return find(
            "sala.id = ?1 and lower(email) = ?2 and ativo = true",
            salaId,
            email.trim().toLowerCase(Locale.ROOT)
        ).firstResultOptional();
    }

    public Optional<ConviteEmail> findAtivoByIdESala(Long conviteId, Long salaId) {
        return find("id = ?1 and sala.id = ?2 and ativo = true", conviteId, salaId).firstResultOptional();
    }

    public List<ConviteEmail> listarPendentesPorEmail(String email) {
        return list(
            "lower(email) = ?1 and status = ?2 and ativo = true",
            email.trim().toLowerCase(Locale.ROOT),
            StatusConvite.PENDENTE
        );
    }

    public List<ConviteEmail> listarAtivosPorSalaPaginado(Long salaId, int page, int pageSize) {
        return find("sala.id = ?1 and ativo = true", Sort.ascending("email"), salaId)
            .page(Page.of(page, pageSize))
            .list();
    }

    public long contarAtivosPorSala(Long salaId) {
        return count("sala.id = ?1 and ativo = true", salaId);
    }

    public long contarAtivosPorSalaEStatus(Long salaId, StatusConvite status) {
        return count("sala.id = ?1 and status = ?2 and ativo = true", salaId, status);
    }

    public List<ConviteEmail> listarPendentesPorSala(Long salaId) {
        return list("sala.id = ?1 and status = ?2 and ativo = true", salaId, StatusConvite.PENDENTE);
    }
}
