package pl.rynek.identity.api.dto;

import jakarta.validation.constraints.Size;

/**
 * Dodanie adresu (wymagane wszystkie pola poza {@code label} i {@code isDefault}) albo edycja (pola pominięte
 * zostają bez zmian). Kształt {@code AddressInput} z rynek-frontend.
 */
public record AddressRequest(
        @Size(max = 40, message = "Nazwa adresu może mieć najwyżej 40 znaków.") String label,
        @Size(max = 80, message = "Imię i nazwisko może mieć najwyżej 80 znaków.") String fullName,
        @Size(max = 20, message = "Numer telefonu jest za długi.") String phone,
        @Size(max = 120, message = "Ulica i numer mogą mieć najwyżej 120 znaków.") String street,
        @Size(max = 6, message = "Podaj kod pocztowy w formacie 00-000.") String postalCode,
        @Size(max = 60, message = "Nazwa miejscowości może mieć najwyżej 60 znaków.") String city,
        Boolean isDefault) {
}
