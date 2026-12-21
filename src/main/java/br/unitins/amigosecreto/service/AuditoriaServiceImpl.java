package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.model.AcaoAuditoria;
import br.unitins.amigosecreto.model.AuditoriaEvento;
import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.AuditoriaEventoRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@ApplicationScoped
public class AuditoriaServiceImpl implements AuditoriaService {

    private static final int MAX_DETALHE = 500;

    @Inject
    AuditoriaEventoRepository auditoriaEventoRepository;

    @Override
    @Transactional
    public void registrar(Usuario usuario, Sala sala, AcaoAuditoria acao, String detalhe) {
        AuditoriaEvento evento = new AuditoriaEvento();
        evento.setUsuario(usuario);
        evento.setSala(sala);
        if (sala != null) {
            evento.setSalaNomeSnapshot(sala.getNome());
        }
        evento.setAcao(acao);
        evento.setDetalhe(truncar(detalhe));
        evento.setOcorridoEm(OffsetDateTime.now(ZoneOffset.UTC));
        auditoriaEventoRepository.persist(evento);
    }

    @Override
    @Transactional
    public void registrarSemSala(Usuario usuario, String salaNomeSnapshot, AcaoAuditoria acao, String detalhe) {
        AuditoriaEvento evento = new AuditoriaEvento();
        evento.setUsuario(usuario);
        evento.setSala(null);
        evento.setSalaNomeSnapshot(salaNomeSnapshot != null && salaNomeSnapshot.length() > 120
            ? salaNomeSnapshot.substring(0, 120)
            : salaNomeSnapshot);
        evento.setAcao(acao);
        evento.setDetalhe(truncar(detalhe));
        evento.setOcorridoEm(OffsetDateTime.now(ZoneOffset.UTC));
        auditoriaEventoRepository.persist(evento);
    }

    private String truncar(String detalhe) {
        if (detalhe == null) {
            return null;
        }
        String limpo = detalhe.trim();
        return limpo.length() <= MAX_DETALHE ? limpo : limpo.substring(0, MAX_DETALHE);
    }
}
