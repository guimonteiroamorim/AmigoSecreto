package br.unitins.amigosecreto.repository;

import br.unitins.amigosecreto.model.SorteioPar;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class SorteioParRepository implements PanacheRepository<SorteioPar> {

    public Optional<SorteioPar> findAtivoPorSalaESorteador(Long salaId, Long sorteadorId) {
        return getEntityManager()
            .createQuery(
                """
                SELECT sp FROM SorteioPar sp
                JOIN FETCH sp.sorteado
                JOIN FETCH sp.sorteador
                WHERE sp.sala.id = :salaId
                  AND sp.sorteador.id = :sorteadorId
                  AND sp.ativo = true
                """,
                SorteioPar.class
            )
            .setParameter("salaId", salaId)
            .setParameter("sorteadorId", sorteadorId)
            .getResultStream()
            .findFirst();
    }

    public List<SorteioPar> listarAtivosPorSala(Long salaId) {
        return getEntityManager()
            .createQuery(
                """
                SELECT sp FROM SorteioPar sp
                JOIN FETCH sp.sorteador
                JOIN FETCH sp.sorteado
                WHERE sp.sala.id = :salaId
                  AND sp.ativo = true
                ORDER BY sp.id ASC
                """,
                SorteioPar.class
            )
            .setParameter("salaId", salaId)
            .getResultList();
    }

    public List<SorteioPar> listarPorSalaERodada(Long salaId, Integer rodada) {
        return getEntityManager()
            .createQuery(
                """
                SELECT sp FROM SorteioPar sp
                JOIN FETCH sp.sorteador
                JOIN FETCH sp.sorteado
                WHERE sp.sala.id = :salaId
                  AND sp.rodada = :rodada
                ORDER BY sp.id ASC
                """,
                SorteioPar.class
            )
            .setParameter("salaId", salaId)
            .setParameter("rodada", rodada)
            .getResultList();
    }

    public int desativarAtivosPorSala(Long salaId) {
        int atualizados = update(
            "ativo = false, dataAlteracao = ?1 where sala.id = ?2 and ativo = true",
            OffsetDateTime.now(ZoneOffset.UTC),
            salaId
        );
        getEntityManager().flush();
        return atualizados;
    }
}
