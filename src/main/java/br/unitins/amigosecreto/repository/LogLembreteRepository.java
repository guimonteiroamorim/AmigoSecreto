package br.unitins.amigosecreto.repository;

import br.unitins.amigosecreto.model.LogLembrete;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class LogLembreteRepository implements PanacheRepository<LogLembrete> {

    public boolean existsByChaveIdempotencia(String chaveIdempotencia) {
        return count("chaveIdempotencia = ?1", chaveIdempotencia) > 0;
    }
}
