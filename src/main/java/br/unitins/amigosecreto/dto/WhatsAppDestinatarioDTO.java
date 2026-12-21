package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.CategoriaDestinatarioLembrete;

public record WhatsAppDestinatarioDTO(
    String nome,
    String email,
    String telefone,
    String telefoneFormatado,
    CategoriaDestinatarioLembrete categoria,
    String mensagemPronta,
    String linkWhatsapp,
    boolean possuiTelefone
) {}
