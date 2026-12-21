package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;

public record AlterarPrazoRequestDTO(
    @NotNull(message = "Novo prazo de confirmacao e obrigatorio.")
    @Future(message = "O novo prazo de confirmacao deve estar no futuro.")
    OffsetDateTime prazoConfirmacao
) {}
