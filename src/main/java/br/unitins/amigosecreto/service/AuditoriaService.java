package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.Usuario;

public interface AuditoriaService {

    void registrar(Usuario usuario, Sala sala, AcaoAuditoria acao, String detalhe);

    void registrarSemSala(Usuario usuario, String salaNomeSnapshot, AcaoAuditoria acao, String detalhe);
}
