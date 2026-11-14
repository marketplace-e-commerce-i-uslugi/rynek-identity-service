package pl.rynek.identity.account;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Preferencje konta: zainteresowania (id kategorii), lokalizacja i motyw. Brak zapisu daje ustawienia domyślne. */
@Service
public class PreferencesService {

    public static final int MAX_INTERESTS = 20;
    public static final int MAX_INTEREST_LENGTH = 60;
    public static final int MAX_LOCATION_LENGTH = 100;
    private static final List<String> THEMES = List.of("light", "dark", "system");

    public record Preferences(List<String> interests, String location, String theme) {
        public static Preferences defaults() {
            return new Preferences(List.of(), null, "system");
        }
    }

    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final Clock clock;

    public PreferencesService(JdbcTemplate jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    public Preferences get(UUID userId) {
        return jdbc.query("select interests, location, theme from user_preferences where user_id = ?",
                rs -> rs.next() ? new Preferences(json.readValue(rs.getString("interests"), new TypeReference<List<String>>() { }),
                        rs.getString("location"), rs.getString("theme")) : Preferences.defaults(), userId);
    }

    /** Zastępuje preferencje w całości (jak {@code PUT}); powtórzone zainteresowania i puste teksty są porządkowane. */
    public Preferences save(UUID userId, List<String> interests, String location, String theme) {
        List<String> cleaned = interests == null ? List.of() : interests.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).distinct().toList();
        if (cleaned.size() > MAX_INTERESTS || cleaned.stream().anyMatch(s -> s.length() > MAX_INTEREST_LENGTH)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Możesz wybrać najwyżej " + MAX_INTERESTS + " zainteresowań.");
        }
        String place = location == null || location.isBlank() ? null : location.trim();
        if (place != null && place.length() > MAX_LOCATION_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lokalizacja może mieć najwyżej " + MAX_LOCATION_LENGTH + " znaków.");
        }
        String mode = theme == null || theme.isBlank() ? "system" : theme;
        if (!THEMES.contains(mode)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Motyw musi być jasny (light), ciemny (dark) albo systemowy (system).");
        }
        jdbc.update("insert into user_preferences (user_id, interests, location, theme, updated_at) values (?, ?, ?, ?, ?) "
                        + "on conflict (user_id) do update set interests = excluded.interests, location = excluded.location, theme = excluded.theme, "
                        + "updated_at = excluded.updated_at",
                userId, json.writeValueAsString(cleaned), place, mode, Timestamp.from(clock.instant()));
        return new Preferences(cleaned, place, mode);
    }
}
