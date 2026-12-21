package br.unitins.amigosecreto.repository;

import br.unitins.amigosecreto.model.TipoTokenAcao;
import br.unitins.amigosecreto.model.TokenAcaoConta;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.OffsetDateTime;
import java.util.Optional;

@ApplicationScoped
public class TokenAcaoContaRepository implements PanacheRepository<TokenAcaoConta> {

    public Optional<TokenAcaoConta> findByTokenHash(String tokenHash) {
        return getEntityManager()
            .createQuery(
                """
                SELECT t FROM TokenAcaoConta t
                JOIN FETCH t.usuario
                WHERE t.tokenHash = :hash
                """,
                TokenAcaoConta.class
            )
            .setParameter("hash", tokenHash)
            .getResultStream()
            .findFirst();
    }

    /**
     * Consumo atomico anti-race condition: apenas uma requisicao concorrente obtem retorno 1.
     */
    public int consumirAtomicamente(String tokenHash, TipoTokenAcao tipo, OffsetDateTime agora) {
        return update(
            "usadoEm = ?1, dataAlteracao = ?1 where tokenHash = ?2 and tipo = ?3 and ativo = true and usadoEm is null and expiraEm > ?1",
            agora,
            tokenHash,
            tipo
        );
    }

    public int invalidarPendentesDoUsuario(Long usuarioId, TipoTokenAcao tipo, OffsetDateTime agora) {
        return update(
            "ativo = false, dataAlteracao = ?1 where usuario.id = ?2 and tipo = ?3 and ativo = true and usadoEm is null",
            agora,
            usuarioId,
            tipo
        );
    }
}
