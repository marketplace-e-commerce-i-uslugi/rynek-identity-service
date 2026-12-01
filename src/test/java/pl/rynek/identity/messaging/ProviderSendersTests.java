package pl.rynek.identity.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.sun.net.httpserver.HttpServer;

/** Resend i SMSAPI sprawdzane na lokalnym serwerze HTTP, bez prawdziwych kluczy i bez Dockera. */
class ProviderSendersTests {

    private HttpServer server;
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> auth = new AtomicReference<>();
    private final AtomicReference<String> body = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String reply = "{}";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestURI().getPath());
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = reply.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Test
    void resendSendsEmailWithBearerKeyAndSender() {
        new ResendEmailSender("re_test_key", "Rynek <no-reply@example.pl>", url())
                .send("anna@example.pl", "Zmiana hasła", "Link: https://x/haslo?token=abc");

        assertThat(path.get()).isEqualTo("/emails");
        assertThat(auth.get()).isEqualTo("Bearer re_test_key");
        assertThat(body.get()).contains("\"from\":\"Rynek <no-reply@example.pl>\"").contains("\"to\":[\"anna@example.pl\"]")
                .contains("\"subject\":\"Zmiana hasła\"").contains("token=abc");
    }

    @Test
    void resendFailureIsLoggedNotThrown() {
        status = 422;
        reply = "{\"message\":\"domain not verified\"}";
        assertThatCode(() -> new ResendEmailSender("k", "Rynek <a@example.pl>", url()).send("a@example.pl", "t", "b"))
                .doesNotThrowAnyException();
    }

    @Test
    void resendRequiresSender() {
        assertThatThrownBy(() -> new ResendEmailSender("k", "", url())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void smsApiSendsFormWithoutPlusAndInTestMode() {
        new SmsApiSender("tok", "Rynek", true, url()).send("+48600100200", "Kod 123456");

        assertThat(path.get()).isEqualTo("/sms.do");
        assertThat(auth.get()).isEqualTo("Bearer tok");
        assertThat(body.get()).contains("to=48600100200").contains("from=Rynek").contains("test=1").contains("format=json");
    }

    @Test
    void smsApiBusinessErrorBecomesServiceUnavailable() {
        reply = "{\"error\":13,\"message\":\"No correct phone numbers\"}";
        assertThatThrownBy(() -> new SmsApiSender("tok", "", false, url()).send("+48600100200", "x"))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(503));
    }

    @Test
    void smsApiHttpErrorBecomesServiceUnavailable() {
        status = 401;
        assertThatThrownBy(() -> new SmsApiSender("bad", "", false, url()).send("+48600100200", "x"))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(503));
    }
}
