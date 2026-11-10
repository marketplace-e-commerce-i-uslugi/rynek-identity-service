-- Adresy dostawy konta. Zamówienie zapisuje kopię adresu (order-service), więc edycja i usunięcie nie zmieniają
-- złożonych zamówień. Najwyżej jeden adres domyślny na konto.
CREATE TABLE addresses (
    id          uuid PRIMARY KEY,
    user_id     uuid         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    label       varchar(40),
    full_name   varchar(80)  NOT NULL,
    phone       varchar(16)  NOT NULL,
    street      varchar(120) NOT NULL,
    postal_code varchar(6)   NOT NULL,
    city        varchar(60)  NOT NULL,
    is_default  boolean      NOT NULL DEFAULT false,
    created_at  timestamptz  NOT NULL
);

CREATE INDEX addresses_user_idx ON addresses (user_id, created_at);
CREATE UNIQUE INDEX addresses_one_default ON addresses (user_id) WHERE is_default;
