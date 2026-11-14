package pl.rynek.identity.account;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import pl.rynek.identity.clients.CatalogClient;
import tools.jackson.databind.JsonNode;

/**
 * Zapisane oferty konta. Przechowujemy tylko id i czas zapisu; kartę (cena, zdjęcie, sprzedawca) pobieramy z catalog przy odczycie,
 * więc oferta wstrzymana albo usunięta znika z listy, a po ponownej publikacji wraca.
 */
@Service
public class SavedOfferService {

    static final int MAX_SAVED = 500;

    public record Page(List<JsonNode> items, String nextCursor) {
    }

    private final JdbcTemplate jdbc;
    private final CatalogClient catalog;
    private final Clock clock;

    public SavedOfferService(JdbcTemplate jdbc, CatalogClient catalog, Clock clock) {
        this.jdbc = jdbc;
        this.catalog = catalog;
        this.clock = clock;
    }

    /** Idempotentne: ponowny zapis nic nie zmienia. Oferta musi istnieć i być opublikowana, a zapisanych jest najwyżej {@value #MAX_SAVED}. */
    public void save(UUID userId, UUID offerId) {
        if (isSaved(userId, offerId)) {
            return;
        }
        if (catalog.cards(List.of(offerId)).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Nie znaleziono oferty.");
        }
        Long saved = jdbc.queryForObject("select count(*) from saved_offers where user_id = ?", Long.class, userId);
        if (saved != null && saved >= MAX_SAVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Możesz zapisać najwyżej " + MAX_SAVED + " ofert. Usuń niepotrzebne i spróbuj ponownie.");
        }
        jdbc.update("insert into saved_offers (user_id, offer_id, saved_at) values (?, ?, ?) on conflict do nothing",
                userId, offerId, Timestamp.from(clock.instant()));
    }

    public void unsave(UUID userId, UUID offerId) {
        jdbc.update("delete from saved_offers where user_id = ? and offer_id = ?", userId, offerId);
    }

    public boolean isSaved(UUID userId, UUID offerId) {
        Long found = jdbc.queryForObject("select count(*) from saved_offers where user_id = ? and offer_id = ?", Long.class, userId, offerId);
        return found != null && found > 0;
    }

    /**
     * Strona zapisanych od najnowszej. Kursor to przesunięcie na liście zapisanych id; oferty, których catalog już nie pokazuje
     * (wstrzymane, usunięte), są pomijane, więc strona bywa krótsza, a następna nadal wskazuje kolejne zapisane.
     */
    public Page list(UUID userId, int offset, int limit) {
        List<UUID> ids = jdbc.queryForList("select offer_id from saved_offers where user_id = ? order by saved_at desc, offer_id limit ? offset ?",
                UUID.class, userId, limit + 1, offset);
        boolean more = ids.size() > limit;
        List<UUID> page = more ? ids.subList(0, limit) : ids;
        return new Page(catalog.cards(page), more ? String.valueOf(offset + limit) : null);
    }
}
