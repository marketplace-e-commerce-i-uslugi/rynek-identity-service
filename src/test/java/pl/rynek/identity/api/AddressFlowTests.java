package pl.rynek.identity.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import pl.rynek.identity.TestcontainersConfig;

/** Adresy dostawy na prawdziwym PostgreSQL. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class AddressFlowTests {

    static final String HOME = "{\"fullName\":\"Anna Nowak\",\"phone\":\"600 100 200\",\"street\":\"ul. Długa 5/2\",\"postalCode\":\"00950\",\"city\":\"Warszawa\"}";
    static final String WORK = "{\"label\":\"Praca\",\"fullName\":\"Anna Nowak\",\"phone\":\"+48600100200\",\"street\":\"ul. Prosta 20\",\"postalCode\":\"00-850\",\"city\":\"Warszawa\",\"isDefault\":true}";

    @Autowired
    MockMvc mvc;

    @Test
    void firstAddressIsDefaultAndDefaultCanMove() throws Exception {
        String token = newUser();
        String home = id(create(token, HOME)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true))
                .andExpect(jsonPath("$.phone").value("+48600100200"))
                .andExpect(jsonPath("$.postalCode").value("00-950")));
        String work = id(create(token, WORK).andExpect(status().isCreated()).andExpect(jsonPath("$.isDefault").value(true)));
        list(token)
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].id", contains(work, home)))
                .andExpect(jsonPath("$[1].isDefault").value(false));

        mvc.perform(patch("/api/v1/users/me/addresses/" + home).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"street\":\"ul. Długa 7\",\"isDefault\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.street").value("ul. Długa 7"))
                .andExpect(jsonPath("$.city").value("Warszawa"))
                .andExpect(jsonPath("$.isDefault").value(true));
        list(token).andExpect(jsonPath("$[*].id", contains(home, work)));

        // Po usunięciu domyślnego domyślnym zostaje pozostały adres.
        mvc.perform(delete("/api/v1/users/me/addresses/" + home).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());
        list(token).andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].isDefault").value(true));
    }

    @Test
    void validationAndOwnership() throws Exception {
        String token = newUser();
        create(token, HOME.replace("00950", "1234"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Podaj kod pocztowy w formacie 00-000."));
        create(token, HOME.replace("\"city\":\"Warszawa\"", "\"city\":\"  \""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Uzupełnij imię i nazwisko, telefon, ulicę, kod pocztowy i miejscowość."));
        create(token, HOME.replace("600 100 200", "12"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Nieprawidłowy numer telefonu."));
        String address = id(create(token, HOME));

        String other = newUser();
        mvc.perform(delete("/api/v1/users/me/addresses/" + address).header(HttpHeaders.AUTHORIZATION, other))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/users/me/addresses")).andExpect(status().isUnauthorized());
    }

    @Test
    void internalLookupRequiresOwner() throws Exception {
        String tokens = register();
        String token = "Bearer " + JsonPath.read(tokens, "$.accessToken");
        String address = id(create(token, HOME));
        String userId = JsonPath.read(mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, token))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(get("/internal/users/" + userId + "/addresses/" + address))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Anna Nowak"));
        mvc.perform(get("/internal/users/" + UUID.randomUUID() + "/addresses/" + address))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Nie znaleźliśmy tego adresu."));
    }

    private ResultActions create(String token, String json) throws Exception {
        return mvc.perform(post("/api/v1/users/me/addresses").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions list(String token) throws Exception {
        return mvc.perform(get("/api/v1/users/me/addresses").header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isOk());
    }

    private String newUser() throws Exception {
        return "Bearer " + JsonPath.read(register(), "$.accessToken");
    }

    private String register() throws Exception {
        String email = "a" + UUID.randomUUID().toString().substring(0, 8) + "@example.pl";
        return mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"tajnehaslo\",\"displayName\":\"Anna Nowak\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private static String id(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
    }
}
