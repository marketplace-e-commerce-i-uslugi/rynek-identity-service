-- Konto założone przez Google nie ma hasła, a usunięte konto nie ma żadnego loginu (dane osobowe są czyszczone,
-- wiersz zostaje, bo inne serwisy przechowują id użytkownika w zamówieniach, rezerwacjach i opiniach).
ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL;
ALTER TABLE users DROP CONSTRAINT users_email_or_phone;
ALTER TABLE users ADD COLUMN google_subject varchar(64) UNIQUE;
ALTER TABLE users ADD COLUMN deleted_at timestamptz;
ALTER TABLE users ADD CONSTRAINT users_email_or_phone_unless_deleted
    CHECK (deleted_at IS NOT NULL OR email IS NOT NULL OR phone IS NOT NULL);

-- Reset hasła: w bazie tylko skrót SHA-256 tokenu z linku. Token działa raz i ograniczony czas.
CREATE TABLE password_reset_tokens (
    token_hash varchar(64) PRIMARY KEY,
    user_id    uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    used_at    timestamptz
);

CREATE INDEX password_reset_tokens_user_id_idx ON password_reset_tokens (user_id);

-- Weryfikacja telefonu: jedna oczekująca prośba na konto (nowa zastępuje starą). Numer trafia do konta dopiero po
-- potwierdzeniu kodu. W bazie skrót kodu i liczba nieudanych prób.
CREATE TABLE phone_verifications (
    user_id    uuid PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    phone      varchar(16) NOT NULL,
    code_hash  varchar(64) NOT NULL,
    sent_at    timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    attempts   int         NOT NULL DEFAULT 0
);
