package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.CategoriaDestinatarioLembrete;
import jakarta.validation.constraints.Size;
import java.util.List;

public record DisparoLembreteRequestDTO(
    List<CategoriaDestinatarioLembrete> publicoAlvo,
    Boolean canalWhatsapp,
    Boolean canalEmail,
    @Size(max = 1000, message = "Mensagem personalizada deve ter no maximo 1000 caracteres.")
    String mensagemPersonalizada
) {}
