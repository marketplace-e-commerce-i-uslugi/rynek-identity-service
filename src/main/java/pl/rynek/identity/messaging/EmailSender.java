package pl.rynek.identity.messaging;

/** Wysyłka e-maila (link resetu hasła). Lokalnie działa {@link SandboxOutbox}; prawdziwy dostawca wymaga kluczy. */
public interface EmailSender {

    void send(String to, String subject, String body);
}
