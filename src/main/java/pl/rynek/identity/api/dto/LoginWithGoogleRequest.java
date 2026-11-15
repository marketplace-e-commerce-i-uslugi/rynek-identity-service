package pl.rynek.identity.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Ciało żądania: Logowanie przez Google. {@code idToken} to ID token z Google Identity Services.
 * Kontrakt: {@code loginWithGoogle} w rynek-frontend/src/app/core/api/identity.api.ts.
 */
public record LoginWithGoogleRequest(
        @NotBlank(message = "Brakuje tokenu Google.") @Size(max = 4096, message = "Token Google jest za długi.") String idToken) {
}
