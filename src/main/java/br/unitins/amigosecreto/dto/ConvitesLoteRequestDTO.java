package br.unitins.amigosecreto.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ConvitesLoteRequestDTO(
    @NotEmpty(message = "Informe ao menos um convite.")
    @Size(max = 100, message = "Limite de 100 convites por operacao.")
    List<@Valid ConviteItemRequestDTO> convites
) {}
