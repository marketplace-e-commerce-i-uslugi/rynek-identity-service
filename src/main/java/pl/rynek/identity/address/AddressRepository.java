package pl.rynek.identity.address;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AddressRepository extends JpaRepository<Address, UUID> {

    /** Domyślny pierwszy, potem od najstarszego. */
    @Query("select a from Address a where a.userId = :userId order by a.isDefault desc, a.createdAt, a.id")
    List<Address> findAllOf(UUID userId);

    Optional<Address> findByIdAndUserId(UUID id, UUID userId);

    int countByUserId(UUID userId);

    /** Przed ustawieniem nowego domyślnego: indeks {@code addresses_one_default} dopuszcza jeden na konto. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Address a set a.isDefault = false where a.userId = :userId and a.isDefault = true")
    void clearDefault(UUID userId);
}
