package br.unitins.amigosecreto.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;

@Entity
@Table(
    name = "participacao_sala",
    uniqueConstraints = @UniqueConstraint(name = "uq_participacao_sala_usuario", columnNames = {"sala_id", "usuario_id"})
)
public class ParticipacaoSala extends DefaultEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sala_id", nullable = false)
    private Sala sala;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "papel_sala", nullable = false, length = 20)
    private PapelSala papelSala = PapelSala.PARTICIPANTE;

    @Column(name = "confirmado", nullable = false)
    private Boolean confirmado = Boolean.TRUE;

    @Column(name = "confirmado_em")
    private OffsetDateTime confirmadoEm;

    @Column(name = "ultimo_lembrete_em")
    private OffsetDateTime ultimoLembreteEm;

    public Sala getSala() {
        return sala;
    }

    public void setSala(Sala sala) {
        this.sala = sala;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public void setUsuario(Usuario usuario) {
        this.usuario = usuario;
    }

    public PapelSala getPapelSala() {
        return papelSala;
    }

    public void setPapelSala(PapelSala papelSala) {
        this.papelSala = papelSala;
    }

    public Boolean getConfirmado() {
        return confirmado;
    }

    public void setConfirmado(Boolean confirmado) {
        this.confirmado = confirmado;
    }

    public boolean isConfirmado() {
        return Boolean.TRUE.equals(this.confirmado);
    }

    public OffsetDateTime getConfirmadoEm() {
        return confirmadoEm;
    }

    public void setConfirmadoEm(OffsetDateTime confirmadoEm) {
        this.confirmadoEm = confirmadoEm;
    }

    public OffsetDateTime getUltimoLembreteEm() {
        return ultimoLembreteEm;
    }

    public void setUltimoLembreteEm(OffsetDateTime ultimoLembreteEm) {
        this.ultimoLembreteEm = ultimoLembreteEm;
    }
}
