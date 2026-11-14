package pl.rynek.identity.api.dto;

import java.util.List;

/**
 * Zainteresowania (id kategorii, najwyżej 20), lokalizacja (miejscowość) i motyw {@code light}, {@code dark} albo {@code system}.
 * Kształt {@code Preferences} z rynek-frontend; {@code PUT} zastępuje preferencje w całości.
 */
public record SetPreferencesRequest(List<String> interests, String location, String theme) {
}
