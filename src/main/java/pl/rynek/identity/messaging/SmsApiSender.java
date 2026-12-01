package pl.rynek.identity.messaging;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/**
 * Prawdziwa wysyłka SMS przez SMSAPI.pl ({@code POST /sms.do}, token OAuth). Włącza się sama, gdy ustawiony jest
 * {@code SMSAPI_TOKEN}. Z {@code SMSAPI_TEST=true} SMSAPI tylko waliduje wiadomość i niczego nie wysyła ani nie rozlicza
 * (tryb testowy). Numer ma format E.164 ({@code +48600100200}); SMSAPI chce go bez plusa. Błąd bramki to 503, bo
 * użytkownik jest zalogowany i wie, że prosił o kod.
 */
@Component
@Primary
@ConditionalOnExpression("!'${rynek.messaging.smsapi.token:}'.isBlank()")
public class SmsApiSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(SmsApiSender.class);

    private final RestClient http;
    private final String sender;
    private final boolean test;

    public SmsApiSender(@Value("${rynek.messaging.smsapi.token}") String token,
                        @Value("${rynek.messaging.smsapi.sender:}") String sender,
                        @Value("${rynek.messaging.smsapi.test:false}") boolean test,
                        @Value("${rynek.messaging.smsapi.base-url:https://api.smsapi.pl}") String baseUrl) {
        this.sender = sender;
        this.test = test;
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory();
        requests.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(requests)
                .defaultHeader("Authorization", "Bearer " + token).build();
    }

    @Override
    public void send(String phone, String text) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("to", phone.startsWith("+") ? phone.substring(1) : phone);
        form.add("message", text);
        form.add("format", "json");
        form.add("encoding", "utf-8");
        if (!sender.isBlank()) {
            form.add("from", sender);
        }
        if (test) {
            form.add("test", "1");
        }
        JsonNode body;
        try {
            body = http.post().uri("/sms.do").contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                    .retrieve().body(JsonNode.class);
        } catch (RuntimeException e) {
            log.error("SMSAPI nie odpowiada: {}", e.getMessage());
            throw unavailable();
        }
        // Błąd biznesowy SMSAPI przychodzi jako HTTP 200 z polami error i message.
        if (body != null && body.has("error")) {
            log.error("SMSAPI odrzuciło wiadomość (kod {}): {}", body.path("error").asText(), body.path("message").asText());
            throw unavailable();
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Nie udało się wysłać SMS. Spróbuj ponownie za chwilę.");
    }
}
