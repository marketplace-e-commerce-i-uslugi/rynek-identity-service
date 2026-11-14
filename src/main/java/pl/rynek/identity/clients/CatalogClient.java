package pl.rynek.identity.clients;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/** Karty ofert z catalog-service ({@code GET /api/v1/offers/batch}): opublikowane, w kolejności {@code ids}, brakujące pominięte. */
@Component
public class CatalogClient {

    private final RestClient http;

    public CatalogClient(@Value("${rynek.catalog.url}") String catalogUrl) {
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory();
        requests.setReadTimeout(Duration.ofSeconds(5));
        this.http = RestClient.builder().baseUrl(catalogUrl).requestFactory(requests).build();
    }

    /** Najwyżej 100 id naraz (limit catalog); niedostępny catalog to 503. */
    public List<JsonNode> cards(Collection<UUID> offerIds) {
        if (offerIds.isEmpty()) {
            return List.of();
        }
        String ids = offerIds.stream().map(UUID::toString).collect(Collectors.joining(","));
        try {
            JsonNode body = http.get().uri(uri -> uri.path("/api/v1/offers/batch").queryParam("ids", ids).build()).retrieve().body(JsonNode.class);
            return body == null ? List.of() : body.valueStream().toList();
        } catch (RestClientResponseException | ResourceAccessException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Oferty są chwilowo niedostępne. Spróbuj ponownie za chwilę.");
        }
    }
}
