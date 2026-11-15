package pl.rynek.identity.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Ciało żądania: Potwierdzenie kodu. Kod z SMS ma sześć cyfr. */
public record ConfirmPhoneVerificationRequest(
        @NotBlank(message = "Podaj kod z SMS.") @Pattern(regexp = "\\s*\\d{6}\\s*", message = "Kod ma sześć cyfr.") String code) {
}
