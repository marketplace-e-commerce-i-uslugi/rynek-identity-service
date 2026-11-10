package pl.rynek.identity.api.dto;

import java.util.UUID;

import pl.rynek.identity.address.Address;

/** Kształt {@code Address} z rynek-frontend (common.ts). */
public record AddressResponse(UUID id, String label, String fullName, String phone, String street, String postalCode,
                              String city, boolean isDefault) {

    public static AddressResponse of(Address a) {
        return new AddressResponse(a.getId(), a.getLabel(), a.getFullName(), a.getPhone(), a.getStreet(), a.getPostalCode(),
                a.getCity(), a.isDefault());
    }
}
