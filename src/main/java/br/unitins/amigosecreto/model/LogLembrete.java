package br.unitins.amigosecreto.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "log_lembrete")
public class LogLembrete extends DefaultEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sala_id", nullable = false)
    private Sala sala;

    @Column(name = "destinatario_email", nullable = false, length = 180)
    private String destinatarioEmail;

    @Column(name = "canal", nullable = false, length = 20)
    private CanalLembrete canal = CanalLembrete.EMAIL;

    @Column(name = "destinatario_telefone", length = 20)
    private String destinatarioTelefone;

    @Column(name = "tipo", nullable = false, length = 30)
    private TipoLembrete tipo;

    @Column(name = "chave_idempotencia", unique = true, length = 200)
    private String chaveIdempotencia;

    @Column(name = "status_envio", nullable = false, length = 20)
    private StatusEnvioLembrete statusEnvio;

    @Column(name = "enviado_em", nullable = false)
    private OffsetDateTime enviadoEm = OffsetDateTime.now(ZoneOffset.UTC);

    @Column(name = "detalhe_erro", length = 500)
    private String detalheErro;

    public Sala getSala() {
        return sala;
    }

    public void setSala(Sala sala) {
        this.sala = sala;
    }

    public String getDestinatarioEmail() {
        return destinatarioEmail;
    }

    public void setDestinatarioEmail(String destinatarioEmail) {
        this.destinatarioEmail = destinatarioEmail;
    }

    public CanalLembrete getCanal() {
        return canal;
    }

    public void setCanal(CanalLembrete canal) {
        this.canal = canal;
    }

    public String getDestinatarioTelefone() {
        return destinatarioTelefone;
    }

    public void setDestinatarioTelefone(String destinatarioTelefone) {
        this.destinatarioTelefone = destinatarioTelefone;
    }

    public TipoLembrete getTipo() {
        return tipo;
    }

    public void setTipo(TipoLembrete tipo) {
        this.tipo = tipo;
    }

    public String getChaveIdempotencia() {
        return chaveIdempotencia;
    }

    public void setChaveIdempotencia(String chaveIdempotencia) {
        this.chaveIdempotencia = chaveIdempotencia;
    }

    public StatusEnvioLembrete getStatusEnvio() {
        return statusEnvio;
    }

    public void setStatusEnvio(StatusEnvioLembrete statusEnvio) {
        this.statusEnvio = statusEnvio;
    }

    public OffsetDateTime getEnviadoEm() {
        return enviadoEm;
    }

    public void setEnviadoEm(OffsetDateTime enviadoEm) {
        this.enviadoEm = enviadoEm;
    }

    public String getDetalheErro() {
        return detalheErro;
    }

    public void setDetalheErro(String detalheErro) {
        this.detalheErro = detalheErro;
    }
}
