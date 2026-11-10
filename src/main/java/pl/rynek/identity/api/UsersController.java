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
import org.springframework.web.bind.annotation.RestController;
import pl.rynek.identity.account.AccountService;
import pl.rynek.identity.api.dto.SetPreferencesRequest;
import pl.rynek.identity.api.dto.SetRolesRequest;
import pl.rynek.identity.api.dto.UpdateMeRequest;
import pl.rynek.identity.api.dto.UserResponse;

import static pl.rynek.identity.common.NotImplemented.notImplemented;

@RestController
public class UsersController {

    private final AccountService accounts;
    private final AddressService addresses;

    public UsersController(AccountService accounts, AddressService addresses) {
        this.accounts = accounts;
        this.addresses = addresses;
    }

    /**
     * Profil zalogowanego. Dostęp: user.
     */
    @GetMapping("/api/v1/users/me")
    public UserResponse getMe(@AuthenticationPrincipal Jwt token) {
        return UserResponse.of(accounts.get(userId(token)));
    }

    /**
     * Zmiana danych profilu. Dostęp: user.
     */
    @PatchMapping("/api/v1/users/me")
    public UserResponse updateMe(@AuthenticationPrincipal Jwt token, @Valid @RequestBody UpdateMeRequest request) {
        return UserResponse.of(accounts.update(userId(token), request));
    }

    /**
     * Usunięcie konta (RODO). Dostęp: user.
     */
    @DeleteMapping("/api/v1/users/me")
    public void deleteMe() {
        throw notImplemented();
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
    public void setPreferences(@RequestBody SetPreferencesRequest request) {
        throw notImplemented();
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
    public void listSavedOffers() {
        throw notImplemented();
    }

    /**
     * Zapisz ofertę. Dostęp: user.
     */
    @PutMapping("/api/v1/users/me/saved/{offerId}")
    public void saveOffer(@PathVariable String offerId) {
        throw notImplemented();
    }

    /**
     * Usuń z zapisanych. Dostęp: user.
     */
    @DeleteMapping("/api/v1/users/me/saved/{offerId}")
    public void unsaveOffer(@PathVariable String offerId) {
        throw notImplemented();
    }

    private static UUID userId(Jwt token) {
        return UUID.fromString(token.getSubject());
    }
}
