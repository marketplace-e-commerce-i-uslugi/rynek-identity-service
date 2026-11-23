package pl.rynek.identity.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {

    /** {@code SELECT ... FOR UPDATE}: wyklucza dwie równoległe rotacje tej samej sesji. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AuthSession s where s.refreshTokenHash = :hash")
    Optional<AuthSession> findForRefreshByTokenHash(String hash);

    @Query("select s from AuthSession s where s.userId = :userId and s.revokedAt is null and s.expiresAt > :now order by s.createdAt desc")
    java.util.List<AuthSession> findActiveOf(UUID userId, Instant now);

    /** Wylogowanie z innych urządzeń: wszystkie aktywne sesje konta poza bieżącą. */
    @Modifying
    @Query("update AuthSession s set s.revokedAt = :now where s.userId = :userId and s.id <> :keep and s.revokedAt is null")
    int revokeOthersOf(UUID userId, UUID keep, Instant now);

    /** Unieważnia wszystkie aktywne sesje konta (zmiana hasła, usunięcie konta). */
    @Modifying
    @Query("update AuthSession s set s.revokedAt = :now where s.userId = :userId and s.revokedAt is null")
    int revokeAllOf(UUID userId, Instant now);
}
