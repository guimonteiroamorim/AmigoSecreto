package br.unitins.amigosecreto.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "usuario")
public class Usuario extends DefaultEntity {

    @Column(name = "keycloak_id", nullable = false, unique = true, length = 64)
    private String keycloakId;

    @Column(name = "google_sub", unique = true, length = 128)
    private String googleSub;

    @Column(name = "nome_completo", nullable = false, length = 120)
    private String nomeCompleto;

    @Column(name = "email", nullable = false, length = 180)
    private String email;

    @Column(name = "telefone", length = 20)
    private String telefone;

    @Column(name = "papel", nullable = false, length = 20)
    private PapelUsuario papel = PapelUsuario.PARTICIPANTE;

    @Column(name = "conta_teste", nullable = false)
    private boolean contaTeste = false;

    @Column(name = "possui_senha_local", nullable = false)
    private boolean possuiSenhaLocal = true;

    @Column(name = "tutorial_participante_concluido_em")
    private OffsetDateTime tutorialParticipanteConcluidoEm;

    @Column(name = "tutorial_admin_concluido_em")
    private OffsetDateTime tutorialAdminConcluidoEm;

    public String getKeycloakId() {
        return keycloakId;
    }

    public void setKeycloakId(String keycloakId) {
        this.keycloakId = keycloakId;
    }

    public String getGoogleSub() {
        return googleSub;
    }

    public void setGoogleSub(String googleSub) {
        this.googleSub = googleSub;
    }

    public String getNomeCompleto() {
        return nomeCompleto;
    }

    public void setNomeCompleto(String nomeCompleto) {
        this.nomeCompleto = nomeCompleto;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getTelefone() {
        return telefone;
    }

    public void setTelefone(String telefone) {
        this.telefone = telefone;
    }

    public PapelUsuario getPapel() {
        return papel;
    }

    public void setPapel(PapelUsuario papel) {
        this.papel = papel;
    }

    public boolean isContaTeste() {
        return contaTeste;
    }

    public void setContaTeste(boolean contaTeste) {
        this.contaTeste = contaTeste;
    }

    public boolean isPossuiSenhaLocal() {
        return possuiSenhaLocal;
    }

    public void setPossuiSenhaLocal(boolean possuiSenhaLocal) {
        this.possuiSenhaLocal = possuiSenhaLocal;
    }

    public OffsetDateTime getTutorialParticipanteConcluidoEm() {
        return tutorialParticipanteConcluidoEm;
    }

    public void setTutorialParticipanteConcluidoEm(OffsetDateTime tutorialParticipanteConcluidoEm) {
        this.tutorialParticipanteConcluidoEm = tutorialParticipanteConcluidoEm;
    }

    public OffsetDateTime getTutorialAdminConcluidoEm() {
        return tutorialAdminConcluidoEm;
    }

    public void setTutorialAdminConcluidoEm(OffsetDateTime tutorialAdminConcluidoEm) {
        this.tutorialAdminConcluidoEm = tutorialAdminConcluidoEm;
    }

    public boolean isTutorialParticipanteConcluido() {
        return tutorialParticipanteConcluidoEm != null;
    }

    public boolean isTutorialAdminConcluido() {
        return tutorialAdminConcluidoEm != null;
    }
}
