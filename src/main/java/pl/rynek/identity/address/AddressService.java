package pl.rynek.identity.address;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pl.rynek.identity.account.Contacts;
import pl.rynek.identity.account.UserAccountRepository;
import pl.rynek.identity.api.dto.AddressRequest;

/**
 * Adresy dostawy. Pierwszy adres staje się domyślny; po usunięciu domyślnego domyślnym zostaje najstarszy z pozostałych.
 */
@Service
public class AddressService {

    static final int MAX_ADDRESSES = 10;
    private static final Pattern POSTAL_CODE = Pattern.compile("\\d{2}-?\\d{3}");
    private static final String MISSING = "Uzupełnij imię i nazwisko, telefon, ulicę, kod pocztowy i miejscowość.";

    private final AddressRepository addresses;
    private final UserAccountRepository users;
    private final Clock clock;

    public AddressService(AddressRepository addresses, UserAccountRepository users, Clock clock) {
        this.addresses = addresses;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Address> list(UUID userId) {
        return addresses.findAllOf(userId);
    }

    @Transactional(readOnly = true)
    public Address get(UUID userId, UUID addressId) {
        return addresses.findByIdAndUserId(addressId, userId).orElseThrow(AddressService::notFound);
    }

    @Transactional
    public Address create(UUID userId, AddressRequest request) {
        if (!users.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Nie znaleźliśmy tego konta.");
        }
        int count = addresses.countByUserId(userId);
        if (count >= MAX_ADDRESSES) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Możesz mieć najwyżej " + MAX_ADDRESSES + " adresów. Usuń któryś z nich.");
        }
        if (anyBlank(request.fullName(), request.phone(), request.street(), request.postalCode(), request.city())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MISSING);
        }
        Address address = new Address(userId, clock.instant());
        apply(address, request);
        boolean makeDefault = count == 0 || Boolean.TRUE.equals(request.isDefault());
        if (makeDefault) {
            addresses.clearDefault(userId);
        }
        address.markDefault(makeDefault);
        return addresses.save(address);
    }

    /** Pola pominięte (null) zostają bez zmian. Domyślności nie da się zdjąć, tylko przenieść na inny adres. */
    @Transactional
    public Address update(UUID userId, UUID addressId, AddressRequest request) {
        Address address = get(userId, addressId);
        apply(address, request);
        if (Boolean.TRUE.equals(request.isDefault()) && !address.isDefault()) {
            addresses.clearDefault(userId);
            address = get(userId, addressId);
            address.markDefault(true);
        }
        return address;
    }

    @Transactional
    public void delete(UUID userId, UUID addressId) {
        Address address = get(userId, addressId);
        addresses.delete(address);
        addresses.flush();
        if (address.isDefault()) {
            addresses.findAllOf(userId).stream().findFirst().ifPresent(next -> next.markDefault(true));
        }
    }

    private static void apply(Address address, AddressRequest request) {
        address.change(
                request.label() == null ? address.getLabel() : blankToNull(request.label()),
                request.fullName() == null ? address.getFullName() : required(request.fullName()),
                request.phone() == null ? address.getPhone() : Contacts.phone(required(request.phone())),
                request.street() == null ? address.getStreet() : required(request.street()),
                request.postalCode() == null ? address.getPostalCode() : postalCode(request.postalCode()),
                request.city() == null ? address.getCity() : required(request.city()));
    }

    private static String postalCode(String raw) {
        String trimmed = raw.trim();
        if (!POSTAL_CODE.matcher(trimmed).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Podaj kod pocztowy w formacie 00-000.");
        }
        String digits = trimmed.replace("-", "");
        return digits.substring(0, 2) + "-" + digits.substring(2);
    }

    private static boolean anyBlank(String... values) {
        for (String value : values) {
            if (value == null || value.isBlank()) {
                return true;
            }
        }
        return false;
    }

    private static String required(String value) {
        if (value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, MISSING);
        }
        return value.trim();
    }

    private static String blankToNull(String value) {
        return value.isBlank() ? null : value.trim();
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Nie znaleźliśmy tego adresu.");
    }
}
