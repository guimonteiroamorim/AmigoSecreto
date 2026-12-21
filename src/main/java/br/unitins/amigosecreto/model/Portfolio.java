package br.unitins.amigosecreto.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "portfolio")
public class Portfolio extends DefaultEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, unique = true)
    private Usuario usuario;

    @Column(name = "nome_exibicao", nullable = false, length = 80)
    private String nomeExibicao;

    @Column(name = "foto_object_key", length = 255)
    private String fotoObjectKey;

    @Column(name = "foto_content_type", length = 60)
    private String fotoContentType;

    @Column(name = "desejos_presente", columnDefinition = "TEXT")
    private String desejosPresente;

    @Column(name = "observacoes_extras", length = 500)
    private String observacoesExtras;

    public Usuario getUsuario() {
        return usuario;
    }

    public void setUsuario(Usuario usuario) {
        this.usuario = usuario;
    }

    public String getNomeExibicao() {
        return nomeExibicao;
    }

    public void setNomeExibicao(String nomeExibicao) {
        this.nomeExibicao = nomeExibicao;
    }

    public String getFotoObjectKey() {
        return fotoObjectKey;
    }

    public void setFotoObjectKey(String fotoObjectKey) {
        this.fotoObjectKey = fotoObjectKey;
    }

    public String getFotoContentType() {
        return fotoContentType;
    }

    public void setFotoContentType(String fotoContentType) {
        this.fotoContentType = fotoContentType;
    }

    public String getDesejosPresente() {
        return desejosPresente;
    }

    public void setDesejosPresente(String desejosPresente) {
        this.desejosPresente = desejosPresente;
    }

    public String getObservacoesExtras() {
        return observacoesExtras;
    }

    public void setObservacoesExtras(String observacoesExtras) {
        this.observacoesExtras = observacoesExtras;
    }

    public boolean possuiFoto() {
        return fotoObjectKey != null && !fotoObjectKey.isBlank();
    }
}
