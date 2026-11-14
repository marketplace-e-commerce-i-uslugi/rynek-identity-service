package pl.rynek.identity.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pl.rynek.identity.TestcontainersConfig;
import pl.rynek.identity.clients.CatalogClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Preferencje i zapisane oferty na prawdziwym PostgreSQL; catalog to atrapa, która zna tylko ofertę zarejestrowaną w teście. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class UserDataFlowTests {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @MockitoBean CatalogClient catalog;

    private final Set<UUID> published = ConcurrentHashMap.newKeySet();

    @BeforeEach
    void setUp() {
        given(catalog.cards(any())).willAnswer(call -> {
            Collection<UUID> ids = call.getArgument(0);
            return ids.stream().filter(published::contains)
                    .map(id -> (JsonNode) json.readTree("{\"id\":\"" + id + "\",\"title\":\"Oferta " + id.toString().substring(0, 4) + "\"}")).toList();
        });
    }

    @Test
    void preferencjeMajaDomyslneIZastepujaSieWCalosci() throws Exception {
        String token = newUser();
        mvc.perform(get("/api/v1/users/me/preferences").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.interests", hasSize(0))).andExpect(jsonPath("$.location", nullValue())).andExpect(jsonPath("$.theme", is("system")));

        putPrefs(token, "{\"interests\":[\"elektronika\",\" moda \",\"elektronika\",\"\"],\"location\":\" Kraków \",\"theme\":\"dark\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.interests", contains("elektronika", "moda")))
                .andExpect(jsonPath("$.location", is("Kraków"))).andExpect(jsonPath("$.theme", is("dark")));
        mvc.perform(get("/api/v1/users/me/preferences").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.interests", contains("elektronika", "moda"))).andExpect(jsonPath("$.theme", is("dark")));

        // PUT zastępuje wszystko: brak pól to ustawienia domyślne.
        putPrefs(token, "{\"interests\":[],\"location\":\"\"}").andExpect(jsonPath("$.interests", hasSize(0)))
                .andExpect(jsonPath("$.location", nullValue())).andExpect(jsonPath("$.theme", is("system")));
        // Preferencje innego konta są osobne.
        String other = newUser();
        mvc.perform(get("/api/v1/users/me/preferences").header(HttpHeaders.AUTHORIZATION, other)).andExpect(jsonPath("$.theme", is("system")));
        mvc.perform(get("/api/v1/users/me/preferences")).andExpect(status().isUnauthorized());
    }

    @Test
    void preferencje_walidacja() throws Exception {
        String token = newUser();
        putPrefs(token, "{\"interests\":[],\"theme\":\"fioletowy\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", is("Motyw musi być jasny (light), ciemny (dark) albo systemowy (system).")));
        StringBuilder many = new StringBuilder("{\"interests\":[");
        for (int i = 0; i < 21; i++) {
            many.append(i == 0 ? "" : ",").append("\"k").append(i).append('"');
        }
        putPrefs(token, many + "],\"theme\":\"light\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", is("Możesz wybrać najwyżej 20 zainteresowań.")));
        putPrefs(token, "{\"interests\":[],\"location\":\"" + "x".repeat(101) + "\"}").andExpect(status().isBadRequest());
        putPrefs(token, "{\"interests\":[\"" + "x".repeat(61) + "\"]}").andExpect(status().isBadRequest());
    }

    @Test
    void zapisaneOferty_zapisOdczytIUsuniecieZeStronicowaniem() throws Exception {
        String token = newUser();
        UUID a = offer();
        UUID b = offer();
        UUID c = offer();
        for (UUID id : List.of(a, b, c)) {
            mvc.perform(put("/api/v1/users/me/saved/" + id).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isNoContent());
            Thread.sleep(5);
        }
        // Ponowny zapis nic nie zmienia (ani kolejności).
        mvc.perform(put("/api/v1/users/me/saved/" + a).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/users/me/saved").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", contains(c.toString(), b.toString(), a.toString()))).andExpect(jsonPath("$.nextCursor", nullValue()));
        String first = mvc.perform(get("/api/v1/users/me/saved").param("limit", "2").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.items", hasSize(2))).andExpect(jsonPath("$.nextCursor", is("2"))).andReturn().getResponse().getContentAsString();
        String next = JsonPath.read(first, "$.nextCursor");
        mvc.perform(get("/api/v1/users/me/saved").param("limit", "2").param("cursor", next).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.items[*].id", contains(a.toString()))).andExpect(jsonPath("$.nextCursor", nullValue()));

        mvc.perform(get("/api/v1/users/me/saved/" + b).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/users/me/saved/" + b).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/users/me/saved/" + b).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/users/me/saved/" + b).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/users/me/saved").header(HttpHeaders.AUTHORIZATION, token)).andExpect(jsonPath("$.items[*].id", contains(c.toString(), a.toString())));
    }

    @Test
    void zapisaneOferty_ofertaWstrzymanaZnikaZListyIWracaPoPublikacji_aCudzeListyNieWchodza() throws Exception {
        String token = newUser();
        UUID offer = offer();
        mvc.perform(put("/api/v1/users/me/saved/" + offer).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isNoContent());
        published.remove(offer);
        mvc.perform(get("/api/v1/users/me/saved").header(HttpHeaders.AUTHORIZATION, token)).andExpect(jsonPath("$.items", hasSize(0)));
        published.add(offer);
        mvc.perform(get("/api/v1/users/me/saved").header(HttpHeaders.AUTHORIZATION, token)).andExpect(jsonPath("$.items", hasSize(1)));
        String other = newUser();
        mvc.perform(get("/api/v1/users/me/saved").header(HttpHeaders.AUTHORIZATION, other)).andExpect(jsonPath("$.items", hasSize(0)));
        mvc.perform(get("/api/v1/users/me/saved/" + offer).header(HttpHeaders.AUTHORIZATION, other)).andExpect(status().isNotFound());
    }

    @Test
    void zapisaneOferty_bledy() throws Exception {
        String token = newUser();
        mvc.perform(put("/api/v1/users/me/saved/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail", is("Nie znaleziono oferty.")));
        mvc.perform(put("/api/v1/users/me/saved/nie-uuid").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/users/me/saved").param("limit", "0").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/users/me/saved").param("cursor", "zly").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/users/me/saved")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/users/me/saved/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    @Test
    void zapisanychJestNajwyzej500() throws Exception {
        String token = newUser();
        UUID userId = UUID.fromString(JsonPath.read(mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, token))
                .andReturn().getResponse().getContentAsString(), "$.id"));
        for (int i = 0; i < 500; i++) {
            jdbc.update("insert into saved_offers (user_id, offer_id, saved_at) values (?, ?, now())", userId, UUID.randomUUID());
        }
        UUID extra = offer();
        mvc.perform(put("/api/v1/users/me/saved/" + extra).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", is("Możesz zapisać najwyżej 500 ofert. Usuń niepotrzebne i spróbuj ponownie.")));
    }

    // --- pomocnicze ---

    private UUID offer() {
        UUID id = UUID.randomUUID();
        published.add(id);
        return id;
    }

    private org.springframework.test.web.servlet.ResultActions putPrefs(String token, String body) throws Exception {
        return mvc.perform(put("/api/v1/users/me/preferences").header(HttpHeaders.AUTHORIZATION, token).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String newUser() throws Exception {
        String email = "u" + UUID.randomUUID().toString().substring(0, 8) + "@example.pl";
        String tokens = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"tajnehaslo\",\"displayName\":\"Anna Nowak\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(tokens, "$.accessToken");
    }
}
