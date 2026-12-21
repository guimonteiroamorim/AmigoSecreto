package br.unitins.amigosecreto.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "configuracao_lembrete_sala")
public class ConfiguracaoLembreteSala {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sala_id", nullable = false, unique = true)
    private Sala sala;

    @Column(name = "ativo", nullable = false)
    private boolean ativo = true;

    @Column(name = "modo_envio", nullable = false, length = 20)
    private ModoEnvioLembrete modoEnvio = ModoEnvioLembrete.AMBOS;

    @Column(name = "canal_whatsapp", nullable = false)
    private boolean canalWhatsapp = true;

    @Column(name = "canal_email", nullable = false)
    private boolean canalEmail = false;

    @Column(name = "notificar_pendentes", nullable = false)
    private boolean notificarPendentes = true;

    @Column(name = "notificar_convidados_sem_conta", nullable = false)
    private boolean notificarConvidadosSemConta = true;

    @Column(name = "notificar_confirmados", nullable = false)
    private boolean notificarConfirmados = false;

    @Column(name = "dias_antes_prazo", nullable = false, length = 50)
    private String diasAntesPrazo = "7,3,1";

    @Column(name = "horario_envio", nullable = false, length = 5)
    private String horarioEnvio = "09:00";

    @Column(name = "mensagem_template", columnDefinition = "TEXT")
    private String mensagemTemplate;

    @Column(name = "atualizado_em", nullable = false)
    private OffsetDateTime atualizadoEm = OffsetDateTime.now(ZoneOffset.UTC);

    @PrePersist
    @PreUpdate
    protected void onTouch() {
        this.atualizadoEm = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public static ConfiguracaoLembreteSala criarPadrao(Sala sala) {
        ConfiguracaoLembreteSala cfg = new ConfiguracaoLembreteSala();
        cfg.setSala(sala);
        cfg.setAtivo(true);
        cfg.setModoEnvio(ModoEnvioLembrete.AMBOS);
        cfg.setCanalWhatsapp(true);
        cfg.setCanalEmail(false);
        cfg.setNotificarPendentes(true);
        cfg.setNotificarConvidadosSemConta(true);
        cfg.setNotificarConfirmados(true);
        String dias = (sala.getLembretesDiasAntes() != null && !sala.getLembretesDiasAntes().isBlank())
            ? sala.getLembretesDiasAntes()
            : "7,3,1";
        cfg.setDiasAntesPrazo(dias);
        cfg.setHorarioEnvio("09:00");
        cfg.setAtualizadoEm(OffsetDateTime.now(ZoneOffset.UTC));
        return cfg;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Sala getSala() { return sala; }
    public void setSala(Sala sala) { this.sala = sala; }

    public boolean isAtivo() { return ativo; }
    public void setAtivo(boolean ativo) { this.ativo = ativo; }

    public ModoEnvioLembrete getModoEnvio() { return modoEnvio; }
    public void setModoEnvio(ModoEnvioLembrete modoEnvio) { this.modoEnvio = modoEnvio; }

    public boolean isCanalWhatsapp() { return canalWhatsapp; }
    public void setCanalWhatsapp(boolean canalWhatsapp) { this.canalWhatsapp = canalWhatsapp; }

    public boolean isCanalEmail() { return canalEmail; }
    public void setCanalEmail(boolean canalEmail) { this.canalEmail = canalEmail; }

    public boolean isNotificarPendentes() { return notificarPendentes; }
    public void setNotificarPendentes(boolean notificarPendentes) { this.notificarPendentes = notificarPendentes; }

    public boolean isNotificarConvidadosSemConta() { return notificarConvidadosSemConta; }
    public void setNotificarConvidadosSemConta(boolean notificarConvidadosSemConta) { this.notificarConvidadosSemConta = notificarConvidadosSemConta; }

    public boolean isNotificarConfirmados() { return notificarConfirmados; }
    public void setNotificarConfirmados(boolean notificarConfirmados) { this.notificarConfirmados = notificarConfirmados; }

    public String getDiasAntesPrazo() { return diasAntesPrazo; }
    public void setDiasAntesPrazo(String diasAntesPrazo) { this.diasAntesPrazo = diasAntesPrazo; }

    public String getHorarioEnvio() { return horarioEnvio; }
    public void setHorarioEnvio(String horarioEnvio) { this.horarioEnvio = horarioEnvio; }

    public String getMensagemTemplate() { return mensagemTemplate; }
    public void setMensagemTemplate(String mensagemTemplate) { this.mensagemTemplate = mensagemTemplate; }

    public OffsetDateTime getAtualizadoEm() { return atualizadoEm; }
    public void setAtualizadoEm(OffsetDateTime atualizadoEm) { this.atualizadoEm = atualizadoEm; }
}
