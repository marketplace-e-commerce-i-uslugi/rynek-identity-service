package pl.rynek.identity.account;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.rynek.identity.auth.AuthService;

/**
 * Usunięcie konta (RODO) po stronie identity: czyści dane osobowe i logowania (e-mail, telefon, hasło, Google, awatar),
 * adresy dostawy, zapisane oferty, preferencje i oczekujące tokeny, a wszystkie sesje unieważnia. Wiersz konta zostaje
 * z imieniem „Usunięty użytkownik”, bo zamówienia, rezerwacje i opinie w innych serwisach wskazują na id użytkownika.
 * Nie dotyka innych serwisów: nie anuluje zamówień ani rezerwacji i nie zamyka kanału.
 */
@Service
public class AccountDeletionService {

    public static final String DELETED_NAME = "Usunięty użytkownik";

    private final AccountService accounts;
    private final AuthService auth;
    private final JdbcTemplate jdbc;
    private final java.time.Clock clock;

    public AccountDeletionService(AccountService accounts, AuthService auth, JdbcTemplate jdbc, java.time.Clock clock) {
        this.accounts = accounts;
        this.auth = auth;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Powtórne wywołanie (np. drugą kartą) niczego nie psuje: konto jest już usunięte, więc dostaje 401 jak każdy token po usunięciu. */
    @Transactional
    public void delete(UUID userId) {
        UserAccount user = accounts.getActive(userId);
        user.anonymize(DELETED_NAME, clock.instant());
        for (String table : new String[]{"addresses", "saved_offers", "user_preferences", "password_reset_tokens", "phone_verifications"}) {
            jdbc.update("DELETE FROM " + table + " WHERE user_id = ?", userId);
        }
        auth.revokeAllSessions(userId);
    }
}
