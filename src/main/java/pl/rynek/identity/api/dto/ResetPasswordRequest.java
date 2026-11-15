package pl.rynek.identity.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Ciało żądania: Ustawienie nowego hasła. {@code token} pochodzi z linku w e-mailu ({@code ?token=…}). */
public record ResetPasswordRequest(
        @NotBlank(message = "Brakuje tokenu z linku.") @Size(max = 200, message = "Token jest za długi.") String token,
        // BCrypt uwzględnia tylko pierwsze 72 bajty hasła.
        @NotBlank(message = "Podaj hasło.") @Size(min = 8, max = 72, message = "Hasło musi mieć od 8 do 72 znaków.") String password) {
}
