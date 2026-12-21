package br.unitins.amigosecreto.service;

import java.util.List;

/**
 * Evento CDI disparado dentro da transacao de sorteio e observado APENAS em AFTER_SUCCESS,
 * garantindo que falhas de SMTP nunca causem rollback de um sorteio ja concluido.
 */
public record SorteioConcluidoEvent(
    Long salaId,
    String nomeSala,
    int rodada,
    boolean refeito,
    List<DestinatarioSorteio> destinatarios
) {
    public record DestinatarioSorteio(String email, String nomeCompleto) {}
}
