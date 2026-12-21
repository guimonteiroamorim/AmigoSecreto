package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SalaUpdateRequestDTO(
    @NotBlank(message = "Nome da sala e obrigatorio.")
    @Size(min = 3, max = 120, message = "Nome da sala deve ter entre 3 e 120 caracteres.")
    String nome,

    @Size(max = 500, message = "Descricao deve ter no maximo 500 caracteres.")
    String descricao,

    @Min(value = 3, message = "Minimo de participantes deve ser no minimo 3.")
    Integer minimoParticipantes,

    @Pattern(
        regexp = "^\\d{1,2}(,\\d{1,2}){0,9}$",
        message = "Lembretes devem seguir o formato de dias separados por virgula (ex.: 7,3,1)."
    )
    String lembretesDiasAntes
) {}
