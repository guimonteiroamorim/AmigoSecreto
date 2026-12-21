package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.ConfiguracaoLembreteRequestDTO;
import br.unitins.amigosecreto.dto.ConfiguracaoLembreteResponseDTO;
import br.unitins.amigosecreto.dto.DisparoLembreteRequestDTO;
import br.unitins.amigosecreto.dto.DisparoLembreteResponseDTO;
import br.unitins.amigosecreto.dto.StatusCanaisLembreteResponseDTO;
import br.unitins.amigosecreto.dto.WhatsAppDestinatarioDTO;
import br.unitins.amigosecreto.model.CategoriaDestinatarioLembrete;
import br.unitins.amigosecreto.model.Usuario;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

public interface LembreteService {

    StatusCanaisLembreteResponseDTO obterStatusCanais();

    ConfiguracaoLembreteResponseDTO obterConfiguracao(Long salaId);

    ConfiguracaoLembreteResponseDTO atualizarConfiguracao(Long salaId, ConfiguracaoLembreteRequestDTO dto, Usuario admin);

    List<WhatsAppDestinatarioDTO> listarFilaWhatsapp(
        Long salaId,
        Set<CategoriaDestinatarioLembrete> publicoAlvo,
        String mensagemPersonalizada
    );

    DisparoLembreteResponseDTO dispararManual(Long salaId, Usuario admin);

    DisparoLembreteResponseDTO dispararManual(Long salaId, DisparoLembreteRequestDTO overrideDto, Usuario admin);

    void processarLembretesAgendados();

    void processarLembretesAgendados(OffsetDateTime referenciaUtc);

    void notificarAdminMinimoInsuficiente(Long salaId, long confirmados);
}
