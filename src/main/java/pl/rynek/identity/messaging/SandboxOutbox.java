package pl.rynek.identity.messaging;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Symulator dostawcy e-maila i SMS: nic nie wychodzi poza serwis. Wiadomości trafiają do pamięci (ostatnie 200) i do logu,
 * a {@code GET /internal/sandbox/outbox} pozwala je odczytać (link resetu, kod SMS) w testach i przy ręcznym sprawdzaniu.
 * Włączony domyślnie ({@code rynek.messaging.provider=sandbox}); innej wartości nie obsługujemy, bo nie ma prawdziwego dostawcy.
 */
@Component
@ConditionalOnProperty(name = "rynek.messaging.provider", havingValue = "sandbox", matchIfMissing = true)
public class SandboxOutbox implements EmailSender, SmsSender {

    private static final Logger log = LoggerFactory.getLogger(SandboxOutbox.class);
    private static final int CAPACITY = 200;

    public record Message(String channel, String to, String subject, String body, Instant at) {
    }

    private final Clock clock;
    private final Deque<Message> messages = new ArrayDeque<>();

    public SandboxOutbox(Clock clock) {
        this.clock = clock;
    }

    @Override
    public void send(String to, String subject, String body) {
        add(new Message("EMAIL", to, subject, body, clock.instant()));
    }

    @Override
    public void send(String phone, String text) {
        add(new Message("SMS", phone, null, text, clock.instant()));
    }

    /** Od najnowszej; {@code to} (e-mail albo telefon) zawęża wynik, pusty zwraca wszystko. */
    public synchronized List<Message> messages(String to) {
        return messages.stream().filter(m -> to == null || to.isBlank() || m.to().equals(to)).toList();
    }

    private synchronized void add(Message message) {
        messages.addFirst(message);
        while (messages.size() > CAPACITY) {
            messages.removeLast();
        }
        log.info("[sandbox] {} do {}: {}", message.channel(), message.to(), message.body().replace('\n', ' '));
    }
}
