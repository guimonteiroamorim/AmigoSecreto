package br.unitins.amigosecreto.model;

import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@MappedSuperclass
public abstract class DefaultEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "data_cadastro", nullable = false, updatable = false)
    private OffsetDateTime dataCadastro;

    @Column(name = "data_alteracao", nullable = false)
    private OffsetDateTime dataAlteracao;

    @Column(name = "ativo", nullable = false)
    private Boolean ativo = Boolean.TRUE;

    @PrePersist
    protected void onCreate() {
        OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);
        if (this.dataCadastro == null) {
            this.dataCadastro = agora;
        }
        this.dataAlteracao = agora;
        if (this.ativo == null) {
            this.ativo = Boolean.TRUE;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.dataAlteracao = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void desativar() {
        this.ativo = Boolean.FALSE;
    }

    public void reativar() {
        this.ativo = Boolean.TRUE;
    }

    public boolean isAtivo() {
        return Boolean.TRUE.equals(this.ativo);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public OffsetDateTime getDataCadastro() {
        return dataCadastro;
    }

    public void setDataCadastro(OffsetDateTime dataCadastro) {
        this.dataCadastro = dataCadastro;
    }

    public OffsetDateTime getDataAlteracao() {
        return dataAlteracao;
    }

    public void setDataAlteracao(OffsetDateTime dataAlteracao) {
        this.dataAlteracao = dataAlteracao;
    }

    public Boolean getAtivo() {
        return ativo;
    }

    public void setAtivo(Boolean ativo) {
        this.ativo = ativo;
    }
}
