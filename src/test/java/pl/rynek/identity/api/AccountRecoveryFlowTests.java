package pl.rynek.identity.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pl.rynek.identity.MutableClock;
import pl.rynek.identity.TestcontainersConfig;
import pl.rynek.identity.messaging.SandboxOutbox;

/** Google, reset hasła, weryfikacja telefonu i usunięcie konta (symulator wiadomości i Google). */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, MutableClock.Config.class})
class AccountRecoveryFlowTests {

    @Autowired
    MockMvc mvc;

    @Autowired
    MutableClock clock;

    @Autowired
    SandboxOutbox outbox;

    @Test
    void googleLoginCreatesAccountThenReusesIt() throws Exception {
        String email = uniqueEmail();
        String first = google("sandbox:" + email + ":Jan Kowalski").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String second = google("sandbox:" + email).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(me(second, "$.id")).isEqualTo(me(first, "$.id"));
        assertThat(me(first, "$.email")).isEqualTo(email);
        assertThat(me(first, "$.displayName")).isEqualTo("Jan Kowalski");
        google("nieprawidlowy").andExpect(status().isUnauthorized());
    }

    @Test
    void googleLoginLinksToExistingPasswordAccount() throws Exception {
        String email = uniqueEmail();
        String registered = register(email).andReturn().getResponse().getContentAsString();
        String viaGoogle = google("sandbox:" + email).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(me(viaGoogle, "$.id")).isEqualTo(me(registered, "$.id"));
    }

    @Test
    void passwordResetSetsNewPasswordOnceAndLogsOutEverywhere() throws Exception {
        String email = uniqueEmail();
        String tokens = register(email).andReturn().getResponse().getContentAsString();

        forgot(email).andExpect(status().isNoContent());
        forgot("nieznany" + email).andExpect(status().isNoContent());
        assertThat(outbox.messages("nieznany" + email)).isEmpty();
        String token = resetToken(email);

        reset(token, "krotkie").andExpect(status().isBadRequest());
        reset(token, "noweHaslo123").andExpect(status().isNoContent());
        reset(token, "jeszczeInne123").andExpect(status().isBadRequest());
        reset("zly-token", "noweHaslo123").andExpect(status().isBadRequest());

        login(email, "tajnehaslo").andExpect(status().isUnauthorized());
        login(email, "noweHaslo123").andExpect(status().isOk());
        json("/api/v1/auth/refresh", "{\"refreshToken\":\"" + JsonPath.read(tokens, "$.refreshToken") + "\"}", null)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void passwordResetTokenExpiresAndRepeatedRequestIsThrottled() throws Exception {
        String email = uniqueEmail();
        register(email);
        forgot(email).andExpect(status().isNoContent());
        forgot(email).andExpect(status().isNoContent());
        assertThat(outbox.messages(email)).hasSize(1);

        String token = resetToken(email);
        clock.advance(Duration.ofHours(2));
        reset(token, "noweHaslo123").andExpect(status().isBadRequest());
    }

    @Test
    void phoneVerificationFlow() throws Exception {
        String tokens = register(uniqueEmail()).andReturn().getResponse().getContentAsString();
        String phone = uniquePhone();

        verifyRequest(tokens, phone).andExpect(status().isNoContent());
        verifyRequest(tokens, phone).andExpect(status().isTooManyRequests());
        String code = smsCode(phone);
        verifyConfirm(tokens, "000000".equals(code) ? "111111" : "000000").andExpect(status().isBadRequest());
        verifyConfirm(tokens, code).andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(tokens)))
                .andExpect(jsonPath("$.phoneVerified").value(true));
        clock.advance(Duration.ofMinutes(2));
        verifyRequest(tokens, phone).andExpect(status().isConflict());
        verifyConfirm(tokens, code).andExpect(status().isBadRequest());
    }

    @Test
    void phoneCodeIsLockedAfterFiveWrongAttemptsAndExpires() throws Exception {
        String tokens = register(uniqueEmail()).andReturn().getResponse().getContentAsString();
        String phone = uniquePhone();
        verifyRequest(tokens, phone).andExpect(status().isNoContent());
        String right = smsCode(phone);
        String wrong = "000000".equals(right) ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            verifyConfirm(tokens, wrong).andExpect(status().isBadRequest());
        }
        verifyConfirm(tokens, right).andExpect(status().isBadRequest());

        clock.advance(Duration.ofMinutes(2));
        verifyRequest(tokens, phone).andExpect(status().isNoContent());
        String fresh = smsCode(phone);
        clock.advance(Duration.ofMinutes(11));
        verifyConfirm(tokens, fresh).andExpect(status().isBadRequest());
    }

    @Test
    void deleteAccountAnonymizesAndBlocksAccess() throws Exception {
        String email = uniqueEmail();
        String tokens = register(email).andReturn().getResponse().getContentAsString();

        mvc.perform(delete("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(tokens))).andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(tokens))).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(tokens))).andExpect(status().isUnauthorized());
        login(email, "tajnehaslo").andExpect(status().isUnauthorized());
        // adres e-mail jest znów wolny
        register(email).andExpect(status().isCreated());
    }

    private String resetToken(String email) {
        Matcher m = Pattern.compile("token=(\\S+)").matcher(outbox.messages(email).get(0).body());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private String smsCode(String phone) {
        Matcher m = Pattern.compile("(\\d{6})").matcher(outbox.messages(phone).get(0).body());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private ResultActions json(String url, String json, String tokens) throws Exception {
        MockHttpServletRequestBuilder request = post(url).contentType(MediaType.APPLICATION_JSON).content(json);
        if (tokens != null) {
            request.header(HttpHeaders.AUTHORIZATION, bearer(tokens));
        }
        return mvc.perform(request);
    }

    private ResultActions google(String idToken) throws Exception {
        return json("/api/v1/auth/oauth/google", "{\"idToken\":\"" + idToken + "\"}", null);
    }

    private ResultActions forgot(String email) throws Exception {
        return json("/api/v1/auth/password/forgot", "{\"email\":\"" + email + "\"}", null);
    }

    private ResultActions reset(String token, String password) throws Exception {
        return json("/api/v1/auth/password/reset", "{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}", null);
    }

    private ResultActions verifyRequest(String tokens, String phone) throws Exception {
        return json("/api/v1/auth/phone/verify/request", "{\"phone\":\"" + phone + "\"}", tokens);
    }

    private ResultActions verifyConfirm(String tokens, String code) throws Exception {
        return json("/api/v1/auth/phone/verify/confirm", "{\"code\":\"" + code + "\"}", tokens);
    }

    private ResultActions register(String email) throws Exception {
        return json("/api/v1/auth/register", "{\"email\":\"" + email + "\",\"password\":\"tajnehaslo\",\"displayName\":\"Anna Nowak\"}", null);
    }

    private ResultActions login(String login, String password) throws Exception {
        return json("/api/v1/auth/login", "{\"login\":\"" + login + "\",\"password\":\"" + password + "\"}", null);
    }

    /** Pole profilu konta, które właśnie dostało tokeny. */
    private String me(String tokens, String path) throws Exception {
        String body = mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(tokens)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, path);
    }

    private static String bearer(String tokensJson) {
        return "Bearer " + JsonPath.read(tokensJson, "$.accessToken");
    }

    private static String uniqueEmail() {
        return "u" + UUID.randomUUID().toString().substring(0, 8) + "@example.pl";
    }

    private static String uniquePhone() {
        return "+48" + (500000000 + (int) (Math.random() * 99999999));
    }
}
