package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.SalaResponseDTO;
import br.unitins.amigosecreto.model.Usuario;
import java.util.Optional;

public interface ModoTesteService {

    Optional<SalaResponseDTO> buscarAtivaDoAdmin(Usuario admin);

    SalaResponseDTO iniciarModoTeste(Usuario admin);

    void sairDoModoTeste(Long salaId, Usuario admin);
}
