package pl.rynek.identity.google;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.web.server.ResponseStatusException;

/**
 * Prawdziwa weryfikacja ID tokenu Google: podpis z publicznych kluczy Google (JWKS), wystawca {@code accounts.google.com},
 * odbiorca równy naszemu {@code GOOGLE_CLIENT_ID} i ważność. Włączana, gdy {@code GOOGLE_CLIENT_ID} jest ustawiony.
 */
public class GoogleJwtVerifier implements GoogleIdTokenVerifier {

    static final String JWKS_URI = "https://www.googleapis.com/oauth2/v3/certs";
    private static final List<String> ISSUERS = List.of("https://accounts.google.com", "accounts.google.com");

    private final JwtDecoder decoder;

    public GoogleJwtVerifier(String clientId) {
        NimbusJwtDecoder nimbus = NimbusJwtDecoder.withJwkSetUri(JWKS_URI).build();
        OAuth2TokenValidator<Jwt> issuer = jwt -> ISSUERS.contains(jwt.getClaimAsString("iss"))
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Zły wystawca tokenu.", null));
        OAuth2TokenValidator<Jwt> audience = jwt -> jwt.getAudience() != null && jwt.getAudience().contains(clientId)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Zły odbiorca tokenu.", null));
        nimbus.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(), issuer, audience));
        this.decoder = nimbus;
    }

    @Override
    public GoogleIdentity verify(String idToken) {
        Jwt jwt;
        try {
            jwt = decoder.decode(idToken.trim());
        } catch (BadJwtException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Nieprawidłowy token Google.");
        } catch (JwtException e) {
            // Nie udało się pobrać kluczy Google: to nie wina użytkownika.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Nie możemy teraz sprawdzić konta Google. Spróbuj ponownie za chwilę.");
        }
        Boolean verified = jwt.getClaimAsBoolean("email_verified");
        return new GoogleIdentity(jwt.getSubject(), jwt.getClaimAsString("email"), Boolean.TRUE.equals(verified), jwt.getClaimAsString("name"));
    }
}
