package pl.rynek.identity.google;

/** Sprawdza ID token z Google Identity Services i oddaje tożsamość. Błędny token to 401, niedostępny Google to 503. */
public interface GoogleIdTokenVerifier {

    GoogleIdentity verify(String idToken);

    /** {@code subject} to stały identyfikator konta Google ({@code sub}); adres e-mail może się zmienić. */
    record GoogleIdentity(String subject, String email, boolean emailVerified, String name) {
    }
}
