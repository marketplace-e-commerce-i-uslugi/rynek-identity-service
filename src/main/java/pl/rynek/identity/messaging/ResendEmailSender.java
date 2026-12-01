package pl.rynek.identity.messaging;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Prawdziwa wysyłka e-maila przez Resend ({@code POST /emails}). Włącza się sama, gdy ustawiony jest {@code RESEND_API_KEY};
 * bez klucza działa symulator {@link SandboxOutbox}. Adres nadawcy ({@code MAIL_FROM}) musi należeć do domeny
 * zweryfikowanej w Resend. Błąd wysyłki trafia do logu, a nie do użytkownika: odpowiedź „nie wysłaliśmy” na reset hasła
 * zdradzałaby, że konto istnieje.
 */
@Component
@Primary
@ConditionalOnExpression("!'${rynek.messaging.resend.api-key:}'.isBlank()")
public class ResendEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(ResendEmailSender.class);

    private final RestClient http;
    private final String from;

    public ResendEmailSender(@Value("${rynek.messaging.resend.api-key}") String apiKey,
                             @Value("${rynek.messaging.resend.from:}") String from,
                             @Value("${rynek.messaging.resend.base-url:https://api.resend.com}") String baseUrl) {
        if (from.isBlank()) {
            throw new IllegalStateException("RESEND_API_KEY jest ustawiony, ale brakuje MAIL_FROM (np. Rynek <no-reply@twojadomena.pl>).");
        }
        this.from = from;
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory();
        requests.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(requests)
                .defaultHeader("Authorization", "Bearer " + apiKey).build();
    }

    @Override
    public void send(String to, String subject, String body) {
        try {
            http.post().uri("/emails").contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("from", from, "to", List.of(to), "subject", subject, "text", body))
                    .retrieve().toBodilessEntity();
        } catch (RuntimeException e) {
            log.error("Resend nie przyjął wiadomości do {}: {}", to, e.getMessage());
        }
    }
}
