package br.unitins.amigosecreto.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConviteItemRequestDTO(
    @NotBlank(message = "E-mail do convidado e obrigatorio.")
    @Email(message = "E-mail do convidado invalido.")
    @Size(max = 180)
    String email,

    @Size(max = 120, message = "Nome sugerido deve ter no maximo 120 caracteres.")
    String nomeSugerido,

    @Size(max = 25, message = "Telefone do convidado deve ter no maximo 25 caracteres.")
    String telefone
) {
    public ConviteItemRequestDTO(String email, String nomeSugerido) {
        this(email, nomeSugerido, null);
    }
}
