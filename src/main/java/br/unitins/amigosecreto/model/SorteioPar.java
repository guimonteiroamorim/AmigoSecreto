package br.unitins.amigosecreto.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "sorteio_par")
public class SorteioPar extends DefaultEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sala_id", nullable = false)
    private Sala sala;

    @Column(name = "rodada", nullable = false)
    private Integer rodada;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sorteador_id", nullable = false)
    private Usuario sorteador;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sorteado_id", nullable = false)
    private Usuario sorteado;

    @Column(name = "primeira_revelacao_em")
    private OffsetDateTime primeiraRevelacaoEm;

    public Sala getSala() {
        return sala;
    }

    public void setSala(Sala sala) {
        this.sala = sala;
    }

    public Integer getRodada() {
        return rodada;
    }

    public void setRodada(Integer rodada) {
        this.rodada = rodada;
    }

    public Usuario getSorteador() {
        return sorteador;
    }

    public void setSorteador(Usuario sorteador) {
        this.sorteador = sorteador;
    }

    public Usuario getSorteado() {
        return sorteado;
    }

    public void setSorteado(Usuario sorteado) {
        this.sorteado = sorteado;
    }

    public OffsetDateTime getPrimeiraRevelacaoEm() {
        return primeiraRevelacaoEm;
    }

    public void setPrimeiraRevelacaoEm(OffsetDateTime primeiraRevelacaoEm) {
        this.primeiraRevelacaoEm = primeiraRevelacaoEm;
    }
}
