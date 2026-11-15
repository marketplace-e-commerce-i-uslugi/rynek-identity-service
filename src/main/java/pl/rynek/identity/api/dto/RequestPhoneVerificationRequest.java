package pl.rynek.identity.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Ciało żądania: Wysłanie kodu SMS. Numer polski (9 cyfr) albo międzynarodowy (+...). */
public record RequestPhoneVerificationRequest(
        @NotBlank(message = "Podaj numer telefonu.") @Size(max = 30, message = "Numer telefonu jest za długi.") String phone) {
}
