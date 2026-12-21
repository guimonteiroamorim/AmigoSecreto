package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

public record SalaRequestDTO(
    @NotBlank(message = "Nome da sala e obrigatorio.")
    @Size(min = 3, max = 120, message = "Nome da sala deve ter entre 3 e 120 caracteres.")
    String nome,

    @Size(max = 500, message = "Descricao deve ter no maximo 500 caracteres.")
    String descricao,

    @NotNull(message = "Prazo de confirmacao e obrigatorio.")
    @Future(message = "Prazo de confirmacao deve estar no futuro.")
    OffsetDateTime prazoConfirmacao,

    @Min(value = 3, message = "Minimo de participantes deve ser no minimo 3.")
    Integer minimoParticipantes,

    @Pattern(
        regexp = "^\\d{1,2}(,\\d{1,2}){0,9}$",
        message = "Lembretes devem seguir o formato de dias separados por virgula (ex.: 7,3,1)."
    )
    String lembretesDiasAntes
) {}
