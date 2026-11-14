-- Zapisane oferty konta (ikona zakładki na karcie oferty, ekran „Zapisane”). Zapisujemy tylko id oferty: karta (cena, zdjęcie, sprzedawca)
-- jest pobierana z catalog przy odczycie, więc zawsze jest aktualna, a oferta wstrzymana albo usunięta znika z listy.
CREATE TABLE saved_offers (
    user_id  uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    offer_id uuid        NOT NULL,
    saved_at timestamptz NOT NULL,
    PRIMARY KEY (user_id, offer_id)
);

CREATE INDEX saved_offers_user_idx ON saved_offers (user_id, saved_at DESC, offer_id);

-- Preferencje z onboardingu i ustawień: zainteresowania (tablica JSON z id kategorii), lokalizacja i motyw (light, dark, system).
CREATE TABLE user_preferences (
    user_id    uuid PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    interests  text         NOT NULL,
    location   varchar(100),
    theme      varchar(10)  NOT NULL,
    updated_at timestamptz  NOT NULL
);
