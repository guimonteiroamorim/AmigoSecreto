package br.unitins.amigosecreto.repository;

import br.unitins.amigosecreto.model.ConfiguracaoLembreteSala;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Optional;

@ApplicationScoped
public class ConfiguracaoLembreteSalaRepository implements PanacheRepository<ConfiguracaoLembreteSala> {

    public Optional<ConfiguracaoLembreteSala> findBySalaId(Long salaId) {
        return find("sala.id = ?1", salaId).firstResultOptional();
    }
}
