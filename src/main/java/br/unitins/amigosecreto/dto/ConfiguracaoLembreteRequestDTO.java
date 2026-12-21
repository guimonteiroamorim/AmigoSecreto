package br.unitins.amigosecreto.dto;

import br.unitins.amigosecreto.model.ModoEnvioLembrete;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ConfiguracaoLembreteRequestDTO(
    boolean ativo,

    @NotNull(message = "Modo de envio e obrigatorio (AUTOMATICO, MANUAL ou AMBOS).")
    ModoEnvioLembrete modoEnvio,

    boolean canalWhatsapp,
    boolean canalEmail,
    boolean notificarPendentes,
    boolean notificarConvidadosSemConta,
    boolean notificarConfirmados,

    @NotBlank(message = "Informe os dias antes do prazo (ex.: 7,3,1).")
    @Pattern(
        regexp = "^\\d{1,2}(\\s*,\\s*\\d{1,2}){0,9}$",
        message = "Dias antes do prazo devem ser numeros separados por virgula (ex.: 7,3,1)."
    )
    String diasAntesPrazo,

    @NotBlank(message = "Horario de envio e obrigatorio (HH:mm).")
    @Pattern(
        regexp = "^([01][0-9]|2[0-3]):[0-5][0-9]$",
        message = "Horario de envio deve seguir o formato HH:mm (ex.: 09:00)."
    )
    String horarioEnvio,

    @Size(max = 1000, message = "Mensagem personalizada deve ter no maximo 1000 caracteres.")
    String mensagemTemplate
) {}
