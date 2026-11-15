package pl.rynek.identity.google;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GoogleConfig {

    private static final Logger log = LoggerFactory.getLogger(GoogleConfig.class);

    /** {@code GOOGLE_CLIENT_ID} ustawiony: prawdziwa weryfikacja; pusty: symulator (tylko do pracy lokalnej). */
    @Bean
    GoogleIdTokenVerifier googleIdTokenVerifier(@Value("${rynek.google.client-id:}") String clientId) {
        if (clientId.isBlank()) {
            log.warn("GOOGLE_CLIENT_ID jest pusty: logowanie przez Google działa na symulatorze i nie sprawdza podpisu tokenu");
            return new SandboxGoogleVerifier();
        }
        return new GoogleJwtVerifier(clientId);
    }
}
