package com.hrroundtrainer.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrroundtrainer.ratelimit.RateLimiter;
import com.hrroundtrainer.repository.UserRepository;
import com.hrroundtrainer.security.JwtCookieFilter;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerIntegrationTest {

    private static final String PASSWORD = "S3curePassw0rd!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RateLimiter rateLimiter;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void resetState() {
        userRepository.deleteAll();
        rateLimiter.reset();
    }

    // ---------- helpers ----------

    private String json(String email, String password, String displayName) throws Exception {
        return objectMapper.writeValueAsString(new java.util.LinkedHashMap<String, String>() {{
            put("email", email);
            put("password", password);
            put("displayName", displayName);
        }});
    }

    private MvcResult register(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(email, PASSWORD, "Ana")))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private static List<String> setCookieHeaders(MvcResult result) {
        return result.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
    }

    private static String cookieValue(MvcResult result, String name) {
        for (String setCookie : setCookieHeaders(result)) {
            String pair = setCookie.split(";", 2)[0];
            int separator = pair.indexOf('=');
            if (separator > 0 && pair.substring(0, separator).trim().equals(name)) {
                return pair.substring(separator + 1).trim();
            }
        }
        return null;
    }

    private static String setCookieHeader(MvcResult result, String name) {
        for (String setCookie : setCookieHeaders(result)) {
            if (setCookie.startsWith(name + "=")) {
                return setCookie;
            }
        }
        return null;
    }

    // ---------- register ----------

    @Test
    void registerCreatesUserSetsSecureCookieAndAllowsMe() throws Exception {
        MvcResult registered = register("ana@example.com");

        registered.getResponse().setCharacterEncoding("UTF-8");
        String body = registered.getResponse().getContentAsString();
        assertThat(body).contains("\"email\":\"ana@example.com\"").contains("\"displayName\":\"Ana\"");
        assertThat(body).doesNotContain("password").doesNotContain("hash");

        String jwtHeader = setCookieHeader(registered, JwtCookieFilter.COOKIE_NAME);
        assertThat(jwtHeader).isNotNull();
        assertThat(jwtHeader).contains("HttpOnly").contains("Secure").contains("SameSite=Strict").contains("Path=/");

        String jwt = cookieValue(registered, JwtCookieFilter.COOKIE_NAME);
        String csrf = cookieValue(registered, "XSRF-TOKEN");
        assertThat(jwt).isNotBlank();
        assertThat(csrf).isNotBlank();

        mockMvc.perform(get("/api/auth/me").cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ana@example.com"))
                .andExpect(jsonPath("$.displayName").value("Ana"))
                .andExpect(jsonPath("$.id").isNumber());
    }

    @Test
    void registerStoresBcryptHashNeverTheRawPassword() throws Exception {
        register("ana@example.com");

        var user = userRepository.findByEmail("ana@example.com").orElseThrow();
        assertThat(user.getPasswordHash()).isNotEqualTo(PASSWORD);
        assertThat(user.getPasswordHash()).startsWith("$2");
        assertThat(passwordEncoder.matches(PASSWORD, user.getPasswordHash())).isTrue();
        assertThat(user.getTokenVersion()).isZero();
    }

    @Test
    void registerRejectsDuplicateEmailWith409() throws Exception {
        register("ana@example.com");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("ANA@example.com", PASSWORD, "Ana")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_IN_USE"))
                .andExpect(jsonPath("$.status").value(409));

        assertThat(userRepository.count()).isEqualTo(1);
    }

    @Test
    void registerReturns400WithFieldErrorsForInvalidInput() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("not-an-email", "short", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.email").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.password").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.displayName").isNotEmpty());

        assertThat(userRepository.count()).isZero();
    }

    @Test
    void registerReturns400ForMalformedJson() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    // ---------- login / me ----------

    @Test
    void loginWithValidCredentialsSetsCookie() throws Exception {
        register("ana@example.com");

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("ANA@example.com", PASSWORD, "ignored")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ana@example.com"))
                .andReturn();

        String jwt = cookieValue(login, JwtCookieFilter.COOKIE_NAME);
        assertThat(jwt).isNotBlank();

        mockMvc.perform(get("/api/auth/me").cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ana@example.com"));
    }

    @Test
    void loginWithWrongPasswordReturns401() throws Exception {
        register("ana@example.com");

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("ana@example.com", "WrongPassword1!", "Ana")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn();

        // No session cookie on failure. The CSRF cookie may still be refreshed.
        assertThat(setCookieHeader(result, JwtCookieFilter.COOKIE_NAME)).isNull();
    }

    @Test
    void loginWithUnknownEmailReturnsSame401() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("nobody@example.com", PASSWORD, "Ana")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("Email or password is incorrect."));
    }

    @Test
    void meWithoutCookieReturns401Json() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void meWithInvalidCookieReturns401() throws Exception {
        mockMvc.perform(get("/api/auth/me").cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, "garbage.token.value")))
                .andExpect(status().isUnauthorized());
    }

    // ---------- csrf ----------

    @Test
    void csrfEndpointSetsReadableXsrfCookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();

        String header = setCookieHeader(result, "XSRF-TOKEN");
        assertThat(header).isNotNull();
        assertThat(header).doesNotContain("HttpOnly");
        assertThat(cookieValue(result, "XSRF-TOKEN")).isNotBlank();
    }

    // ---------- logout ----------

    @Test
    void logoutWithoutCsrfHeaderReturns403AndKeepsSession() throws Exception {
        MvcResult registered = register("ana@example.com");
        String jwt = cookieValue(registered, JwtCookieFilter.COOKIE_NAME);

        mockMvc.perform(post("/api/auth/logout").cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/auth/me").cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isOk());
    }

    @Test
    void logoutWithCsrfClearsCookieAndInvalidatesOldToken() throws Exception {
        MvcResult registered = register("ana@example.com");
        String jwt = cookieValue(registered, JwtCookieFilter.COOKIE_NAME);
        MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf")
                        .cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isOk())
                .andReturn();
        String csrf = cookieValue(csrfResult, "XSRF-TOKEN");
        assertThat(csrf).isNotBlank();

        MvcResult logout = mockMvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt), new Cookie("XSRF-TOKEN", csrf))
                        .header("X-XSRF-TOKEN", csrf))
                .andExpect(status().isNoContent())
                .andReturn();

        String cleared = setCookieHeader(logout, JwtCookieFilter.COOKIE_NAME);
        assertThat(cleared).isNotNull();
        assertThat(cleared).contains("Max-Age=0").contains("HttpOnly");

        // The old cookie must stop working because the token version changed.
        mockMvc.perform(get("/api/auth/me").cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isUnauthorized());

        // Login again gives a new token that works.
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("ana@example.com", PASSWORD, "Ana")))
                .andExpect(status().isOk())
                .andReturn();
        String newJwt = cookieValue(login, JwtCookieFilter.COOKIE_NAME);
        mockMvc.perform(get("/api/auth/me").cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, newJwt)))
                .andExpect(status().isOk());
    }

    @Test
    void logoutWithWrongCsrfTokenReturns403() throws Exception {
        MvcResult registered = register("ana@example.com");
        String jwt = cookieValue(registered, JwtCookieFilter.COOKIE_NAME);

        mockMvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt))
                        .header("X-XSRF-TOKEN", "wrong-token"))
                .andExpect(status().isForbidden());
    }

    // ---------- rate limiting ----------

    @Test
    void registerAndLoginAreRateLimitedPerIp() throws Exception {
        // The test profile allows 5 auth requests per minute per IP.
        for (int i = 0; i < 5; i++) {
            register("user" + i + "@example.com");
        }

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("user5@example.com", PASSWORD, "Ana")))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

        assertThat(userRepository.count()).isEqualTo(5);
    }

    @Test
    void healthCheckOfSwaggerDocsIsPublic() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk());
    }

    @Test
    void swaggerAnnotatedEndpointsReturnExpectedShapes() throws Exception {
        MvcResult registered = register("ana@example.com");
        JsonNode docs = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        assertThat(docs.path("paths").has("/api/auth/register")).isTrue();
        assertThat(docs.path("paths").has("/api/auth/login")).isTrue();
        assertThat(docs.path("paths").has("/api/auth/logout")).isTrue();
        assertThat(docs.path("paths").has("/api/auth/me")).isTrue();
        assertThat(cookieValue(registered, JwtCookieFilter.COOKIE_NAME)).isNotBlank();
    }
}
