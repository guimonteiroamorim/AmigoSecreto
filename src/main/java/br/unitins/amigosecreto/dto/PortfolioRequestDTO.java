package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PortfolioRequestDTO(
    @NotBlank(message = "Nome de exibicao e obrigatorio.")
    @Size(min = 2, max = 80, message = "Nome de exibicao deve ter entre 2 e 80 caracteres.")
    String nomeExibicao,

    @Size(max = 2000, message = "Desejos de presente devem ter no maximo 2000 caracteres.")
    String desejosPresente,

    @Size(max = 500, message = "Observacoes extras devem ter no maximo 500 caracteres.")
    String observacoesExtras
) {}
