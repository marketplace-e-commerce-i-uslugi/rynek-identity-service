package pl.rynek.identity.api;

import java.util.UUID;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import pl.rynek.identity.account.AccountService;
import pl.rynek.identity.address.AddressService;
import pl.rynek.identity.api.dto.AddressResponse;
import pl.rynek.identity.api.dto.LinkChannelRequest;
import pl.rynek.identity.api.dto.UserResponse;

@RestController
public class InternalUsersController {

    private final AccountService accounts;
    private final AddressService addresses;

    public InternalUsersController(AccountService accounts, AddressService addresses) {
        this.accounts = accounts;
        this.addresses = addresses;
    }

    /**
     * Dane użytkownika dla innych serwisów. Dostęp: int.
     */
    @GetMapping("/internal/users/{userId}")
    public UserResponse getUser(@PathVariable String userId) {
        return UserResponse.of(accounts.get(parse(userId)));
    }

    /**
     * Przypięcie kanału do konta przez channel-service (tymczasowo zamiast zdarzenia {@code channel.created}). Dostęp: int.
     */
    @PutMapping("/internal/users/{userId}/channel")
    public UserResponse linkChannel(@PathVariable String userId, @Valid @RequestBody LinkChannelRequest request) {
        return UserResponse.of(accounts.linkChannel(parse(userId), request.channelId(), request.channelHandle()));
    }

    /**
     * Adres konta do zapisania w zamówieniu (order-service). 404, gdy adres nie należy do konta. Dostęp: int.
     */
    @GetMapping("/internal/users/{userId}/addresses/{addressId}")
    public AddressResponse getAddress(@PathVariable String userId, @PathVariable UUID addressId) {
        return AddressResponse.of(addresses.get(parse(userId), addressId));
    }

    private static UUID parse(String userId) {
        try {
            return UUID.fromString(userId);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Nie znaleźliśmy tego konta.");
        }
    }
}
