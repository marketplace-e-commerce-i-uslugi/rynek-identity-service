package pl.rynek.identity.api;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pl.rynek.identity.messaging.SandboxOutbox;

/** Podgląd wiadomości z symulatora (link resetu hasła, kod SMS). Tylko {@code /internal}, więc gateway tego nie wystawia. */
@RestController
@ConditionalOnProperty(name = "rynek.messaging.provider", havingValue = "sandbox", matchIfMissing = true)
public class InternalSandboxController {

    private final SandboxOutbox outbox;

    public InternalSandboxController(SandboxOutbox outbox) {
        this.outbox = outbox;
    }

    /** Wiadomości od najnowszej, opcjonalnie dla jednego adresu lub numeru. Dostęp: int. */
    @GetMapping("/internal/sandbox/outbox")
    public List<SandboxOutbox.Message> outbox(@RequestParam(required = false) String to) {
        return outbox.messages(to);
    }
}
