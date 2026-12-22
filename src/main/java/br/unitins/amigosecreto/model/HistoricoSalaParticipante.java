package br.unitins.amigosecreto.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "historico_sala_participante")
public class HistoricoSalaParticipante {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "historico_sala_id", nullable = false)
    private HistoricoSala historicoSala;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "nome_snapshot", nullable = false, length = 120)
    private String nomeSnapshot;

    @Column(name = "papel_sala_snapshot", nullable = false, length = 20)
    private String papelSalaSnapshot;

    @Column(name = "amigo_usuario_id")
    private Long amigoUsuarioId;

    @Column(name = "amigo_nome_snapshot", nullable = false, length = 120)
    private String amigoNomeSnapshot;

    @Column(name = "amigo_nome_exibicao_snapshot", length = 80)
    private String amigoNomeExibicaoSnapshot;

    @Column(name = "amigo_dicas_snapshot", columnDefinition = "TEXT")
    private String amigoDicasSnapshot;

    @Column(name = "amigo_observacoes_snapshot", length = 500)
    private String amigoObservacoesSnapshot;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public HistoricoSala getHistoricoSala() {
        return historicoSala;
    }

    public void setHistoricoSala(HistoricoSala historicoSala) {
        this.historicoSala = historicoSala;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public void setUsuarioId(Long usuarioId) {
        this.usuarioId = usuarioId;
    }

    public String getNomeSnapshot() {
        return nomeSnapshot;
    }

    public void setNomeSnapshot(String nomeSnapshot) {
        this.nomeSnapshot = nomeSnapshot;
    }

    public String getPapelSalaSnapshot() {
        return papelSalaSnapshot;
    }

    public void setPapelSalaSnapshot(String papelSalaSnapshot) {
        this.papelSalaSnapshot = papelSalaSnapshot;
    }

    public Long getAmigoUsuarioId() {
        return amigoUsuarioId;
    }

    public void setAmigoUsuarioId(Long amigoUsuarioId) {
        this.amigoUsuarioId = amigoUsuarioId;
    }

    public String getAmigoNomeSnapshot() {
        return amigoNomeSnapshot;
    }

    public void setAmigoNomeSnapshot(String amigoNomeSnapshot) {
        this.amigoNomeSnapshot = amigoNomeSnapshot;
    }

    public String getAmigoNomeExibicaoSnapshot() {
        return amigoNomeExibicaoSnapshot;
    }

    public void setAmigoNomeExibicaoSnapshot(String amigoNomeExibicaoSnapshot) {
        this.amigoNomeExibicaoSnapshot = amigoNomeExibicaoSnapshot;
    }

    public String getAmigoDicasSnapshot() {
        return amigoDicasSnapshot;
    }

    public void setAmigoDicasSnapshot(String amigoDicasSnapshot) {
        this.amigoDicasSnapshot = amigoDicasSnapshot;
    }

    public String getAmigoObservacoesSnapshot() {
        return amigoObservacoesSnapshot;
    }

    public void setAmigoObservacoesSnapshot(String amigoObservacoesSnapshot) {
        this.amigoObservacoesSnapshot = amigoObservacoesSnapshot;
    }
}
