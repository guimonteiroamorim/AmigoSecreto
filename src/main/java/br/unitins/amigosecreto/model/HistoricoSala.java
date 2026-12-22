package br.unitins.amigosecreto.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "historico_sala")
public class HistoricoSala {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sala_origem_id")
    private Long salaOrigemId;

    @Column(name = "nome_sala", nullable = false, length = 120)
    private String nomeSala;

    @Column(name = "descricao_valor", length = 500)
    private String descricaoValor;

    @Column(name = "organizador_usuario_id")
    private Long organizadorUsuarioId;

    @Column(name = "organizador_nome_snapshot", nullable = false, length = 120)
    private String organizadorNomeSnapshot;

    @Column(name = "rodada", nullable = false)
    private Integer rodada;

    @Column(name = "data_prazo_sorteio")
    private OffsetDateTime dataPrazoSorteio;

    @Column(name = "data_sorteio", nullable = false)
    private OffsetDateTime dataSorteio;

    @Column(name = "total_participantes", nullable = false)
    private Integer totalParticipantes;

    @Column(name = "substituida", nullable = false)
    private boolean substituida = false;

    @Column(name = "sala_excluida", nullable = false)
    private boolean salaExcluida = false;

    @Column(name = "sala_excluida_em")
    private OffsetDateTime salaExcluidaEm;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    @OneToMany(mappedBy = "historicoSala", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<HistoricoSalaParticipante> participantes = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        if (this.criadoEm == null) {
            this.criadoEm = OffsetDateTime.now(ZoneOffset.UTC);
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getSalaOrigemId() {
        return salaOrigemId;
    }

    public void setSalaOrigemId(Long salaOrigemId) {
        this.salaOrigemId = salaOrigemId;
    }

    public String getNomeSala() {
        return nomeSala;
    }

    public void setNomeSala(String nomeSala) {
        this.nomeSala = nomeSala;
    }

    public String getDescricaoValor() {
        return descricaoValor;
    }

    public void setDescricaoValor(String descricaoValor) {
        this.descricaoValor = descricaoValor;
    }

    public Long getOrganizadorUsuarioId() {
        return organizadorUsuarioId;
    }

    public void setOrganizadorUsuarioId(Long organizadorUsuarioId) {
        this.organizadorUsuarioId = organizadorUsuarioId;
    }

    public String getOrganizadorNomeSnapshot() {
        return organizadorNomeSnapshot;
    }

    public void setOrganizadorNomeSnapshot(String organizadorNomeSnapshot) {
        this.organizadorNomeSnapshot = organizadorNomeSnapshot;
    }

    public Integer getRodada() {
        return rodada;
    }

    public void setRodada(Integer rodada) {
        this.rodada = rodada;
    }

    public OffsetDateTime getDataPrazoSorteio() {
        return dataPrazoSorteio;
    }

    public void setDataPrazoSorteio(OffsetDateTime dataPrazoSorteio) {
        this.dataPrazoSorteio = dataPrazoSorteio;
    }

    public OffsetDateTime getDataSorteio() {
        return dataSorteio;
    }

    public void setDataSorteio(OffsetDateTime dataSorteio) {
        this.dataSorteio = dataSorteio;
    }

    public Integer getTotalParticipantes() {
        return totalParticipantes;
    }

    public void setTotalParticipantes(Integer totalParticipantes) {
        this.totalParticipantes = totalParticipantes;
    }

    public boolean isSubstituida() {
        return substituida;
    }

    public void setSubstituida(boolean substituida) {
        this.substituida = substituida;
    }

    public boolean isSalaExcluida() {
        return salaExcluida;
    }

    public void setSalaExcluida(boolean salaExcluida) {
        this.salaExcluida = salaExcluida;
    }

    public OffsetDateTime getSalaExcluidaEm() {
        return salaExcluidaEm;
    }

    public void setSalaExcluidaEm(OffsetDateTime salaExcluidaEm) {
        this.salaExcluidaEm = salaExcluidaEm;
    }

    public OffsetDateTime getCriadoEm() {
        return criadoEm;
    }

    public void setCriadoEm(OffsetDateTime criadoEm) {
        this.criadoEm = criadoEm;
    }

    public List<HistoricoSalaParticipante> getParticipantes() {
        return participantes;
    }

    public void setParticipantes(List<HistoricoSalaParticipante> participantes) {
        this.participantes = participantes;
    }
}
