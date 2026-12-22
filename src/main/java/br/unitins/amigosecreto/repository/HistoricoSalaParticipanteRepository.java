package br.unitins.amigosecreto.repository;

import br.unitins.amigosecreto.model.HistoricoSalaParticipante;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class HistoricoSalaParticipanteRepository implements PanacheRepository<HistoricoSalaParticipante> {

    public List<HistoricoSalaParticipante> listarPorHistoricoSala(Long historicoSalaId) {
        return list("historicoSala.id = ?1 order by id asc", historicoSalaId);
    }

    public Optional<HistoricoSalaParticipante> findPorHistoricoEUsuario(Long historicoSalaId, Long usuarioId) {
        return find("historicoSala.id = ?1 and usuarioId = ?2", historicoSalaId, usuarioId).firstResultOptional();
    }
}
