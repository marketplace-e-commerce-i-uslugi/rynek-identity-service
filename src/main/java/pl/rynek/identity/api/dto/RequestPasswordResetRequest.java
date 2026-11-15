package pl.rynek.identity.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Ciało żądania: Prośba o reset hasła. */
public record RequestPasswordResetRequest(
        @NotBlank(message = "Podaj adres e-mail.") @Email(message = "Podaj poprawny adres e-mail.")
        @Size(max = 254, message = "Adres e-mail jest za długi.") String email) {
}
