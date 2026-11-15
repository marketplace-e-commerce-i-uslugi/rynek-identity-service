package pl.rynek.identity.api;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import pl.rynek.identity.address.AddressService;
import pl.rynek.identity.api.dto.AddressRequest;
import pl.rynek.identity.api.dto.AddressResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.RestController;
import pl.rynek.identity.account.AccountDeletionService;
import pl.rynek.identity.account.AccountService;
import pl.rynek.identity.account.PreferencesService;
import pl.rynek.identity.account.SavedOfferService;
import pl.rynek.identity.api.dto.SetPreferencesRequest;
import pl.rynek.identity.api.dto.SetRolesRequest;
import pl.rynek.identity.api.dto.UpdateMeRequest;
import pl.rynek.identity.api.dto.UserResponse;

@RestController
public class UsersController {

    private final AccountService accounts;
    private final AddressService addresses;
    private final SavedOfferService saved;
    private final PreferencesService preferences;
    private final AccountDeletionService deletion;

    public UsersController(AccountService accounts, AddressService addresses, SavedOfferService saved, PreferencesService preferences,
                           AccountDeletionService deletion) {
        this.deletion = deletion;
        this.accounts = accounts;
        this.addresses = addresses;
        this.saved = saved;
        this.preferences = preferences;
    }

    /**
     * Profil zalogowanego. Dostęp: user.
     */
    @GetMapping("/api/v1/users/me")
    public UserResponse getMe(@AuthenticationPrincipal Jwt token) {
        return UserResponse.of(accounts.getActive(userId(token)));
    }

    /**
     * Zmiana danych profilu. Dostęp: user.
     */
    @PatchMapping("/api/v1/users/me")
    public UserResponse updateMe(@AuthenticationPrincipal Jwt token, @Valid @RequestBody UpdateMeRequest request) {
        return UserResponse.of(accounts.update(userId(token), request));
    }

    /**
     * Usunięcie konta (RODO): czyści dane osobowe i unieważnia sesje. Dostęp: user.
     */
    @DeleteMapping("/api/v1/users/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMe(@AuthenticationPrincipal Jwt token) {
        deletion.delete(userId(token));
    }

    /**
     * Wybór ról z onboardingu (kupujący / usługodawca / merchant). Dostęp: user.
     */
    @PutMapping("/api/v1/users/me/roles")
    public UserResponse setRoles(@AuthenticationPrincipal Jwt token, @Valid @RequestBody SetRolesRequest request) {
        return UserResponse.of(accounts.chooseRoles(userId(token), request.roles()));
    }

    /**
     * Zainteresowania, lokalizacja, motyw jasny/ciemny. Dostęp: user.
     */
    @PutMapping("/api/v1/users/me/preferences")
    public PreferencesService.Preferences setPreferences(@AuthenticationPrincipal Jwt token, @RequestBody SetPreferencesRequest request) {
        return preferences.save(userId(token), request.interests(), request.location(), request.theme());
    }

    /**
     * Zapisane preferencje (ustawienia domyślne, gdy konto ich jeszcze nie zapisało). Dostęp: user.
     */
    @GetMapping("/api/v1/users/me/preferences")
    public PreferencesService.Preferences getPreferences(@AuthenticationPrincipal Jwt token) {
        return preferences.get(userId(token));
    }

    /**
     * Lista adresów. Dostęp: user.
     */
    @GetMapping("/api/v1/users/me/addresses")
    public List<AddressResponse> listAddresses(@AuthenticationPrincipal Jwt token) {
        return addresses.list(userId(token)).stream().map(AddressResponse::of).toList();
    }

    /**
     * Dodanie adresu. Dostęp: user. Pierwszy adres staje się domyślny.
     */
    @PostMapping("/api/v1/users/me/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    public AddressResponse createAddress(@AuthenticationPrincipal Jwt token, @Valid @RequestBody AddressRequest request) {
        return AddressResponse.of(addresses.create(userId(token), request));
    }

    /**
     * Edycja adresu. Dostęp: user.
     */
    @PatchMapping("/api/v1/users/me/addresses/{addressId}")
    public AddressResponse updateAddress(@AuthenticationPrincipal Jwt token, @PathVariable UUID addressId,
                                         @Valid @RequestBody AddressRequest request) {
        return AddressResponse.of(addresses.update(userId(token), addressId, request));
    }

    /**
     * Usunięcie adresu. Dostęp: user.
     */
    @DeleteMapping("/api/v1/users/me/addresses/{addressId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAddress(@AuthenticationPrincipal Jwt token, @PathVariable UUID addressId) {
        addresses.delete(userId(token), addressId);
    }

    /**
     * Zapisane oferty. Dostęp: user.
     */
    @GetMapping("/api/v1/users/me/saved")
    public SavedOfferService.Page listSavedOffers(@AuthenticationPrincipal Jwt token, @RequestParam(required = false) String cursor,
                                                  @RequestParam(required = false) Integer limit) {
        return saved.list(userId(token), offset(cursor), limit(limit));
    }

    /**
     * Zapisz ofertę. Dostęp: user.
     */
    @PutMapping("/api/v1/users/me/saved/{offerId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveOffer(@AuthenticationPrincipal Jwt token, @PathVariable String offerId) {
        saved.save(userId(token), offerId(offerId));
    }

    /**
     * Czy oferta jest zapisana: 204 albo 404 (ikona zakładki na karcie oferty nie musi pobierać całej listy). Dostęp: user.
     */
    @GetMapping("/api/v1/users/me/saved/{offerId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void isOfferSaved(@AuthenticationPrincipal Jwt token, @PathVariable String offerId) {
        if (!saved.isSaved(userId(token), offerId(offerId))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Oferta nie jest zapisana.");
        }
    }

    /**
     * Usuń z zapisanych. Dostęp: user.
     */
    @DeleteMapping("/api/v1/users/me/saved/{offerId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsaveOffer(@AuthenticationPrincipal Jwt token, @PathVariable String offerId) {
        saved.unsave(userId(token), offerId(offerId));
    }

    private static UUID offerId(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Nie znaleziono oferty.");
        }
    }

    private static int offset(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return 0;
        }
        try {
            int value = Integer.parseInt(cursor);
            if (value >= 0) {
                return value;
            }
        } catch (NumberFormatException e) {
            // niżej: 400
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nieprawidłowy kursor.");
    }

    private static int limit(Integer limit) {
        if (limit == null) {
            return 20;
        }
        if (limit < 1 || limit > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Limit musi wynosić od 1 do 50.");
        }
        return limit;
    }

    private static UUID userId(Jwt token) {
        return UUID.fromString(token.getSubject());
    }
}
