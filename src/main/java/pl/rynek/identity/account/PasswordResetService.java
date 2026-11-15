package pl.rynek.identity.account;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pl.rynek.identity.auth.AuthService;
import pl.rynek.identity.common.Secrets;
import pl.rynek.identity.messaging.EmailSender;

/**
 * Reset hasła. Prośba zawsze wygląda tak samo, niezależnie od tego, czy konto istnieje (bez ujawniania, kto ma konto).
 * Token z linku jest losowy, działa raz przez godzinę, a w bazie jest tylko jego skrót. Nowa prośba unieważnia poprzednią,
 * a kolejna wcześniej niż po minucie jest po cichu pomijana. Zmiana hasła wylogowuje ze wszystkich urządzeń.
 */
@Service
public class PasswordResetService {

    static final Duration TOKEN_TTL = Duration.ofHours(1);
    static final Duration COOLDOWN = Duration.ofMinutes(1);

    private final UserAccountRepository users;
    private final AccountService accounts;
    private final AuthService auth;
    private final EmailSender email;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final String frontendUrl;

    public PasswordResetService(UserAccountRepository users, AccountService accounts, AuthService auth, EmailSender email,
                                JdbcTemplate jdbc, Clock clock, @Value("${rynek.frontend-url}") String frontendUrl) {
        this.users = users;
        this.accounts = accounts;
        this.auth = auth;
        this.email = email;
        this.jdbc = jdbc;
        this.clock = clock;
        this.frontendUrl = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
    }

    @Transactional
    public void request(String rawEmail) {
        String address = Contacts.email(rawEmail);
        UserAccount user = users.findByEmail(address).orElse(null);
        if (user == null || user.isDeleted()) {
            return;
        }
        Instant now = clock.instant();
        List<Timestamp> last = jdbc.query("SELECT max(created_at) FROM password_reset_tokens WHERE user_id = ?",
                (rs, i) -> rs.getTimestamp(1), user.getId());
        if (!last.isEmpty() && last.get(0) != null && now.isBefore(last.get(0).toInstant().plus(COOLDOWN))) {
            return;
        }
        jdbc.update("DELETE FROM password_reset_tokens WHERE user_id = ? AND used_at IS NULL", user.getId());
        String token = Secrets.token();
        jdbc.update("INSERT INTO password_reset_tokens (token_hash, user_id, created_at, expires_at) VALUES (?, ?, ?, ?)",
                Secrets.sha256(token), user.getId(), Timestamp.from(now), Timestamp.from(now.plus(TOKEN_TTL)));
        email.send(address, "Zmiana hasła w Rynku",
                "Cześć " + user.getDisplayName() + ",\n\n"
                        + "Ktoś poprosił o zmianę hasła do Twojego konta w Rynku. Ustaw nowe hasło tutaj:\n"
                        + frontendUrl + "/haslo?token=" + token + "\n\n"
                        + "Link działa przez godzinę i tylko raz. Jeśli to nie Ty, zignoruj tę wiadomość: Twoje hasło się nie zmieni.");
    }

    /** Blokada wiersza tokenu: dwa równoległe żądania z tym samym linkiem nie ustawią hasła dwa razy. */
    @Transactional
    public void reset(String token, String newPassword) {
        List<Row> rows = jdbc.query("SELECT user_id, expires_at, used_at FROM password_reset_tokens WHERE token_hash = ? FOR UPDATE",
                (rs, i) -> new Row((UUID) rs.getObject(1), rs.getTimestamp(2).toInstant(), rs.getTimestamp(3)), Secrets.sha256(token.trim()));
        Instant now = clock.instant();
        if (rows.isEmpty() || rows.get(0).usedAt() != null || !now.isBefore(rows.get(0).expiresAt())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Link do zmiany hasła wygasł albo został już użyty. Poproś o nowy.");
        }
        UUID userId = rows.get(0).userId();
        accounts.setPassword(userId, newPassword);
        jdbc.update("UPDATE password_reset_tokens SET used_at = ? WHERE token_hash = ?", Timestamp.from(now), Secrets.sha256(token.trim()));
        jdbc.update("DELETE FROM password_reset_tokens WHERE user_id = ? AND used_at IS NULL", userId);
        auth.revokeAllSessions(userId);
    }

    private record Row(UUID userId, Instant expiresAt, Timestamp usedAt) {
    }
}
