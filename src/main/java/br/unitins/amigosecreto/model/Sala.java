package br.unitins.amigosecreto.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;

@Entity
@Table(name = "sala")
public class Sala extends DefaultEntity {

    @Column(name = "nome", nullable = false, length = 120)
    private String nome;

    @Column(name = "descricao", length = 500)
    private String descricao;

    @Column(name = "codigo_convite", nullable = false, unique = true, length = 64)
    private String codigoConvite;

    @Column(name = "prazo_confirmacao", nullable = false)
    private OffsetDateTime prazoConfirmacao;

    @Column(name = "status", nullable = false, length = 20)
    private StatusSala status = StatusSala.ABERTA;

    @Column(name = "minimo_participantes", nullable = false)
    private Integer minimoParticipantes = 3;

    @Column(name = "lembretes_dias_antes", nullable = false, length = 50)
    private String lembretesDiasAntes = "7,3,1";

    @Column(name = "sorteado_em")
    private OffsetDateTime sorteadoEm;

    @Column(name = "numero_rodada", nullable = false)
    private Integer numeroRodada = 0;

    @Column(name = "modo_teste", nullable = false)
    private boolean modoTeste = false;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "criado_por_id", nullable = false)
    private Usuario criadoPor;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getDescricao() {
        return descricao;
    }

    public void setDescricao(String descricao) {
        this.descricao = descricao;
    }

    public String getCodigoConvite() {
        return codigoConvite;
    }

    public void setCodigoConvite(String codigoConvite) {
        this.codigoConvite = codigoConvite;
    }

    public OffsetDateTime getPrazoConfirmacao() {
        return prazoConfirmacao;
    }

    public void setPrazoConfirmacao(OffsetDateTime prazoConfirmacao) {
        this.prazoConfirmacao = prazoConfirmacao;
    }

    public StatusSala getStatus() {
        return status;
    }

    public void setStatus(StatusSala status) {
        this.status = status;
    }

    public Integer getMinimoParticipantes() {
        return minimoParticipantes;
    }

    public void setMinimoParticipantes(Integer minimoParticipantes) {
        this.minimoParticipantes = minimoParticipantes;
    }

    public String getLembretesDiasAntes() {
        return lembretesDiasAntes;
    }

    public void setLembretesDiasAntes(String lembretesDiasAntes) {
        this.lembretesDiasAntes = lembretesDiasAntes;
    }

    public OffsetDateTime getSorteadoEm() {
        return sorteadoEm;
    }

    public void setSorteadoEm(OffsetDateTime sorteadoEm) {
        this.sorteadoEm = sorteadoEm;
    }

    public Integer getNumeroRodada() {
        return numeroRodada;
    }

    public void setNumeroRodada(Integer numeroRodada) {
        this.numeroRodada = numeroRodada;
    }

    public boolean isModoTeste() {
        return modoTeste;
    }

    public void setModoTeste(boolean modoTeste) {
        this.modoTeste = modoTeste;
    }

    public Usuario getCriadoPor() {
        return criadoPor;
    }

    public void setCriadoPor(Usuario criadoPor) {
        this.criadoPor = criadoPor;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}
