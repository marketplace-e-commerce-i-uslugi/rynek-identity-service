package pl.rynek.identity.google;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import pl.rynek.identity.common.Secrets;

/**
 * Symulator Google bez kluczy: nie sprawdza podpisu, więc działa tylko, gdy {@code GOOGLE_CLIENT_ID} jest pusty.
 * Akceptuje {@code sandbox:<e-mail>[:<nazwa>]} oraz zastępczy token z frontendu {@code google-id-token}
 * (konto {@value #DEFAULT_EMAIL}). Adres e-mail zawsze uchodzi za potwierdzony.
 */
public class SandboxGoogleVerifier implements GoogleIdTokenVerifier {

    static final String PLACEHOLDER = "google-id-token";
    static final String DEFAULT_EMAIL = "google.sandbox@example.pl";
    private static final String PREFIX = "sandbox:";

    @Override
    public GoogleIdentity verify(String idToken) {
        String token = idToken.trim();
        if (token.equals(PLACEHOLDER)) {
            return identity(DEFAULT_EMAIL, "Użytkownik Google");
        }
        if (token.startsWith(PREFIX)) {
            String[] parts = token.substring(PREFIX.length()).split(":", 2);
            if (parts[0].contains("@")) {
                return identity(parts[0], parts.length > 1 && !parts[1].isBlank() ? parts[1] : null);
            }
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Nieprawidłowy token Google.");
    }

    private static GoogleIdentity identity(String email, String name) {
        String normalized = email.trim().toLowerCase(java.util.Locale.ROOT);
        return new GoogleIdentity("sandbox-" + Secrets.sha256(normalized).substring(0, 20), normalized, true, name);
    }
}
