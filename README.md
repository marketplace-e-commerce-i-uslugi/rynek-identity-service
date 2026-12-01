# rynek-identity-service

`identity-service` — konta, logowanie, role, profil

> Status: **konta i logowanie działają**: rejestracja, logowanie, odświeżanie i wylogowanie, profil (`GET`/`PATCH /users/me`), role z onboardingu, adresy dostawy (najwyżej 10, jeden domyślny; pierwszy staje się domyślny), JWKS, `GET /internal/users/{id}`, przypinanie kanału (`PUT /internal/users/{id}/channel`) i adres dla zamówień (`GET /internal/users/{id}/addresses/{addressId}`). Działają też: logowanie przez Google (`idToken`; bez `GOOGLE_CLIENT_ID` symulator przyjmuje `sandbox:<e-mail>[:<nazwa>]`, konto łączy się z istniejącym po e-mailu), reset hasła (`forgot` zawsze 204, link `/haslo?token=…` ważny godzinę i jednorazowy, kolejna prośba wcześniej niż po minucie jest pomijana, zmiana hasła wylogowuje wszędzie), weryfikacja telefonu (kod 6 cyfr, 10 minut, 5 prób, nowy kod po minucie) i `DELETE /users/me` (anonimizacja konta i sesje unieważnione; zamówień, kanału ani rezerwacji nie rusza). E-mail i SMS trafiają domyślnie do symulatora (`GET /internal/sandbox/outbox?to=`). Prawdziwy dostawca włącza się sam, gdy jest klucz: e-mail przez Resend (`RESEND_API_KEY`, `MAIL_FROM`; błąd wysyłki trafia do logu, a nie do użytkownika, żeby reset hasła nie zdradzał istnienia konta), SMS przez SMSAPI.pl (`SMSAPI_TOKEN`, `SMSAPI_SENDER`, `SMSAPI_TEST=true` tylko waliduje wiadomość; błąd bramki to 503). Logowanie Google z `GOOGLE_CLIENT_ID` weryfikuje podpis prawdziwego ID tokenu (frontend czyta Client ID z `/config.json`). Zapisane oferty: `PUT`/`DELETE /users/me/saved/{offerId}` (idempotentne, oferta musi być opublikowana, najwyżej 500), `GET /users/me/saved` (od najnowszej, kursor to przesunięcie, karty z catalog; wstrzymana albo usunięta oferta znika z listy i wraca po publikacji) i `GET /users/me/saved/{offerId}` (204 albo 404, endpoint spoza dokumentu architektury). Preferencje: `PUT /users/me/preferences` zastępuje je w całości (zainteresowania do 20, lokalizacja do 100 znaków, motyw `light`/`dark`/`system`), `GET /users/me/preferences` (endpoint spoza dokumentu architektury) oddaje zapis albo ustawienia domyślne. Zależność: catalog (`/api/v1/offers/batch`).

## Uruchomienie

Wymaga PostgreSQL z `rynek-infra/local` (baza `identity`):

```bash
docker compose -f ../rynek-infra/local/docker-compose.yml up -d
./mvnw spring-boot:run   # port 8081, zmienna PORT
./mvnw verify            # testy; Testcontainers uruchamia własny PostgreSQL, wymaga Dockera
```

| Zmienna | Domyślnie | Znaczenie |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | `jdbc:postgresql://localhost:5432/identity`, `identity`, `identity` | Baza serwisu |
| `JWT_PRIVATE_KEY` | pusty | Klucz RSA (PEM, PKCS#8) do podpisu tokenów. Pusty: klucz generowany przy starcie, tylko lokalnie |
| `JWT_ISSUER` | `rynek-identity` | Claim `iss`; musi się zgadzać z gateway |
| `JWT_ACCESS_TOKEN_TTL`, `JWT_REFRESH_TOKEN_TTL` | `15m`, `30d` | Ważność tokenów |
| `JWT_REFRESH_REUSE_GRACE` | `30s` | Czas po rotacji, w którym ponowne użycie starego refresh tokenu nie unieważnia sesji |

Schemat zakłada Flyway (`src/main/resources/db/migration`). Hibernate tylko sprawdza zgodność encji (`ddl-auto: validate`).

- Swagger UI: http://localhost:8081/swagger-ui.html
- Zdrowie: http://localhost:8081/actuator/health

## Zakres i endpointy

_Skopiowane z `rynek-docs/architektura/rynek-endpointy-mikroserwisy.md`. Od teraz to repozytorium jest właścicielem tej specyfikacji._

Ekrany: 1 Onboarding, Profil, każdy ekran wymagający logowania.

| Metoda | Ścieżka | Opis | Dostęp |
|---|---|---|---|
| POST | `/api/v1/auth/register` | Rejestracja (e-mail/telefon + hasło) | pub |
| POST | `/api/v1/auth/login` | Logowanie, zwraca access + refresh token | pub |
| POST | `/api/v1/auth/oauth/google` | Logowanie przez Google | pub |
| POST | `/api/v1/auth/refresh` | Odświeżenie tokenu | pub |
| POST | `/api/v1/auth/logout` | Unieważnienie refresh tokenu | user |
| POST | `/api/v1/auth/password/forgot` | Prośba o reset hasła | pub |
| POST | `/api/v1/auth/password/reset` | Ustawienie nowego hasła | pub |
| POST | `/api/v1/auth/phone/verify/request` | Wysłanie kodu SMS | user |
| POST | `/api/v1/auth/phone/verify/confirm` | Potwierdzenie kodu | user |
| GET | `/api/v1/users/me` | Profil zalogowanego | user |
| PATCH | `/api/v1/users/me` | Zmiana danych profilu | user |
| DELETE | `/api/v1/users/me` | Usunięcie konta (RODO) | user |
| PUT | `/api/v1/users/me/roles` | Wybór ról z onboardingu (kupujący / usługodawca / merchant) | user |
| PUT | `/api/v1/users/me/preferences` | Zainteresowania, lokalizacja, motyw jasny/ciemny | user |
| GET | `/api/v1/users/me/addresses` | Lista adresów | user |
| POST | `/api/v1/users/me/addresses` | Dodanie adresu | user |
| PATCH | `/api/v1/users/me/addresses/{addressId}` | Edycja adresu | user |
| DELETE | `/api/v1/users/me/addresses/{addressId}` | Usunięcie adresu | user |
| GET | `/api/v1/users/me/saved` | Zapisane oferty | user |
| PUT | `/api/v1/users/me/saved/{offerId}` | Zapisz ofertę | user |
| DELETE | `/api/v1/users/me/saved/{offerId}` | Usuń z zapisanych | user |
| GET | `/internal/users/{userId}` | Dane użytkownika dla innych serwisów | int |
| PUT | `/internal/users/{userId}/channel` | Przypięcie kanału utworzonego w channel-service (`{channelId, channelHandle}`); tymczasowo zamiast zdarzenia `channel.created`. 403 bez roli usługodawcy/merchanta, 409 gdy konto ma inny kanał | int |
| GET | `/internal/users/{userId}/addresses/{addressId}` | Adres do zapisania w zamówieniu (order-service); 404, gdy nie należy do konta | int |
| GET | `/internal/auth/jwks` | Klucze publiczne JWT (JWKS) dla gateway i serwisów | int |

### Token dostępowy

Uzgodnione z `rynek-api-gateway`, które waliduje token:

- JWT podpisany RS256; klucz publiczny w `GET /internal/auth/jwks` (format JWK Set, z `kid`);
- claimy: `iss` = `rynek-identity`, `sub` = id użytkownika, `roles` = lista z `BUYER`, `SERVICE_PROVIDER`, `MERCHANT`, `ADMIN`, `sid` = id sesji, `exp`, `iat`;
- `kid` to odcisk klucza (RFC 7638), więc ten sam klucz ma zawsze ten sam `kid`;
- gateway z `JWT_ENFORCE=true` sprawdza token przez JWKS. identity sprawdza go też sam, więc endpointy `user` są chronione także przy `JWT_ENFORCE=false`.

### Sesje i refresh token

- Każde logowanie lub rejestracja tworzy sesję (tabela `sessions`). Refresh token to losowy ciąg, a w bazie jest tylko jego skrót SHA-256.
- `POST /auth/refresh` rotuje token: stary przestaje działać. Ponowne użycie zrotowanego tokenu (ktoś ma jego kopię) unieważnia całą sesję i zapisuje ostrzeżenie w logu (tabela `used_refresh_tokens`, OAuth 2.0 Security BCP).
- Wyjątek: ponowne użycie w ciągu `JWT_REFRESH_REUSE_GRACE` (30 s) od rotacji to zwykle druga karta przeglądarki. Dostaje 401, ale sesja trwa, a frontend przejmuje tokeny zapisane przez pierwszą kartę. Równoległe odświeżenia tej samej sesji są szeregowane blokadą wiersza (`SELECT ... FOR UPDATE`). Nowy access token ma aktualne role, więc po onboardingu role trafiają do tokenu przy najbliższym odświeżeniu (najpóźniej po 15 min).
- `POST /auth/logout` kończy tylko bieżącą sesję (`sid` z tokenu). Wydany access token działa do wygaśnięcia, bo nikt nie sprawdza go w bazie.
- Na endpointach `pub` i `/internal/**` nagłówek `Authorization` jest ignorowany, więc wygasły access token nie blokuje logowania ani `POST /auth/refresh`.
- Login to e-mail (zapisywany małymi literami) albo telefon (E.164; 9 cyfr bez prefiksu = `+48`). Złe hasło i nieznany login dają tę samą odpowiedź `401`.

### Do zrobienia

- `user.registered` i `user.roles-changed` (Kafka): jeszcze nie publikowane, bo projekt nie ma Kafki.
- `channelId`/`channelHandle` w profilu są puste, dopóki channel-service nie wystawia kanałów.
- Google, reset hasła i SMS czekają na dostawców (§ Dane i zależności).

## Zdarzenia Kafka

Wiersze z §17, w których występuje `identity` (publikuje lub słucha).

| Zdarzenie | Publikuje | Słuchają |
|---|---|---|
| `user.registered`, `user.roles-changed` | identity | channel, notification |

## Dane i zależności

- **Magazyn danych:** PostgreSQL
- **Zależności:** Google OAuth, bramka SMS, dostawca e-mail
- **Kontrakty:** `rynek-contracts/openapi/` i `rynek-contracts/events/`
- **Lokalne uruchomienie:** `rynek-infra/local/`

## Kolejność budowy

Etap z §19: 1. `api-gateway`, `identity-service`, `channel-service` — konta i kanały.

## Wyjątki routingu

Gateway (§2) kieruje ruch po prefiksie ścieżki, a poniższe endpointy leżą pod prefiksem innego serwisu. Gateway obsługuje je trasami szczegółowymi (`order: -1`), które mają pierwszeństwo przed trasami po prefiksie. Ścieżki pozostają bez zmian (decyzja z 2026-10-24). Test `RoutingTests` w `rynek-api-gateway` sprawdza, czy każda z nich trafia do właściwego serwisu.

- `/api/v1/users/me/following`: należy do `channel-service` (prefiks wskazuje `identity-service`).
