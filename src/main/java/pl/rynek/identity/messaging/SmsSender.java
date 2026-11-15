package pl.rynek.identity.messaging;

/** Wysyłka SMS (kod weryfikacyjny telefonu). Lokalnie działa {@link SandboxOutbox}; prawdziwa bramka wymaga kluczy. */
public interface SmsSender {

    void send(String phone, String text);
}
