package br.unitins.amigosecreto.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "convite_email")
public class ConviteEmail extends DefaultEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sala_id", nullable = false)
    private Sala sala;

    @Column(name = "email", nullable = false, length = 180)
    private String email;

    @Column(name = "nome_sugerido", length = 120)
    private String nomeSugerido;

    @Column(name = "telefone", length = 20)
    private String telefone;

    @Column(name = "status", nullable = false, length = 20)
    private StatusConvite status = StatusConvite.PENDENTE;

    @Column(name = "ultimo_lembrete_em")
    private OffsetDateTime ultimoLembreteEm;

    public Sala getSala() {
        return sala;
    }

    public void setSala(Sala sala) {
        this.sala = sala;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getNomeSugerido() {
        return nomeSugerido;
    }

    public void setNomeSugerido(String nomeSugerido) {
        this.nomeSugerido = nomeSugerido;
    }

    public String getTelefone() {
        return telefone;
    }

    public void setTelefone(String telefone) {
        this.telefone = telefone;
    }

    public StatusConvite getStatus() {
        return status;
    }

    public void setStatus(StatusConvite status) {
        this.status = status;
    }

    public OffsetDateTime getUltimoLembreteEm() {
        return ultimoLembreteEm;
    }

    public void setUltimoLembreteEm(OffsetDateTime ultimoLembreteEm) {
        this.ultimoLembreteEm = ultimoLembreteEm;
    }
}
