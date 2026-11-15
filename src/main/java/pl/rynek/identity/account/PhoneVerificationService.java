package pl.rynek.identity.account;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pl.rynek.identity.common.Secrets;
import pl.rynek.identity.messaging.SmsSender;

/**
 * Weryfikacja telefonu kodem SMS. Prośba przyjmuje numer (to też sposób na ustawienie numeru), ale konto dostaje go
 * dopiero po potwierdzeniu kodu. Kod ma sześć cyfr, działa 10 minut i pozwala na 5 prób, a nowy kod można poprosić
 * najwcześniej po minucie. Nowa prośba zastępuje poprzednią.
 */
@Service
public class PhoneVerificationService {

    static final Duration CODE_TTL = Duration.ofMinutes(10);
    static final Duration COOLDOWN = Duration.ofMinutes(1);
    static final int MAX_ATTEMPTS = 5;

    private final AccountService accounts;
    private final UserAccountRepository users;
    private final SmsSender sms;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public PhoneVerificationService(AccountService accounts, UserAccountRepository users, SmsSender sms, JdbcTemplate jdbc, Clock clock) {
        this.accounts = accounts;
        this.users = users;
        this.sms = sms;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional
    public void request(UUID userId, String rawPhone) {
        String phone = Contacts.phone(rawPhone);
        UserAccount user = accounts.getActive(userId);
        if (phone.equals(user.getPhone()) && user.isPhoneVerified()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ten numer jest już potwierdzony.");
        }
        if (!phone.equals(user.getPhone()) && users.existsByPhone(phone)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Konto z tym numerem telefonu już istnieje.");
        }
        Instant now = clock.instant();
        List<Timestamp> sent = jdbc.query("SELECT sent_at FROM phone_verifications WHERE user_id = ?", (rs, i) -> rs.getTimestamp(1), userId);
        if (!sent.isEmpty() && now.isBefore(sent.get(0).toInstant().plus(COOLDOWN))) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Kod został już wysłany. Poczekaj minutę przed kolejną prośbą.");
        }
        String code = Secrets.sixDigitCode();
        jdbc.update("""
                INSERT INTO phone_verifications (user_id, phone, code_hash, sent_at, expires_at, attempts) VALUES (?, ?, ?, ?, ?, 0)
                ON CONFLICT (user_id) DO UPDATE SET phone = EXCLUDED.phone, code_hash = EXCLUDED.code_hash,
                    sent_at = EXCLUDED.sent_at, expires_at = EXCLUDED.expires_at, attempts = 0
                """, userId, phone, hash(userId, phone, code), Timestamp.from(now), Timestamp.from(now.plus(CODE_TTL)));
        sms.send(phone, "Rynek: Twój kod weryfikacyjny to " + code + ". Działa 10 minut. Nikomu go nie podawaj.");
    }

    /** Bez wycofania przy 400: zliczona próba (albo skasowany wygasły kod) musi zostać zapisana. */
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void confirm(UUID userId, String code) {
        accounts.getActive(userId);
        List<Pending> rows = jdbc.query("SELECT phone, code_hash, expires_at, attempts FROM phone_verifications WHERE user_id = ? FOR UPDATE",
                (rs, i) -> new Pending(rs.getString(1), rs.getString(2), rs.getTimestamp(3).toInstant(), rs.getInt(4)), userId);
        if (rows.isEmpty()) {
            throw bad("Najpierw poproś o kod SMS.");
        }
        Pending pending = rows.get(0);
        if (!clock.instant().isBefore(pending.expiresAt())) {
            jdbc.update("DELETE FROM phone_verifications WHERE user_id = ?", userId);
            throw bad("Kod wygasł. Poproś o nowy.");
        }
        if (pending.attempts() >= MAX_ATTEMPTS) {
            jdbc.update("DELETE FROM phone_verifications WHERE user_id = ?", userId);
            throw bad("Za dużo błędnych prób. Poproś o nowy kod.");
        }
        if (!Secrets.sameHash(pending.codeHash(), hash(userId, pending.phone(), code.trim()))) {
            jdbc.update("UPDATE phone_verifications SET attempts = attempts + 1 WHERE user_id = ?", userId);
            throw bad("Nieprawidłowy kod.");
        }
        jdbc.update("DELETE FROM phone_verifications WHERE user_id = ?", userId);
        accounts.verifyPhone(userId, pending.phone());
    }

    /** Kod wiąże się z kontem i numerem, więc nie da się użyć go dla innego numeru. */
    private static String hash(UUID userId, String phone, String code) {
        return Secrets.sha256(userId + "|" + phone + "|" + code);
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private record Pending(String phone, String codeHash, Instant expiresAt, int attempts) {
    }
}
