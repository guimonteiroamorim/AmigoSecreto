package br.unitins.amigosecreto.dto;

public record StatusCanaisLembreteResponseDTO(
    String modoEmail,
    boolean emailEntregaReal,
    String emailDescricao,
    String provedorWhatsapp,
    boolean whatsappAutomaticoAtivo,
    String whatsappDescricao
) {}
