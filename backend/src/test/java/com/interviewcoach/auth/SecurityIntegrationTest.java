package com.interviewcoach.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.auth.dto.AuthDtos;
import com.interviewcoach.auth.repository.UserRepository;
import com.interviewcoach.auth.service.AuthService;
import com.interviewcoach.auth.web.AuthController;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.config.AppProperties;
import com.interviewcoach.config.SecurityConfig;
import com.interviewcoach.config.TimeConfig;
import com.interviewcoach.security.CookieService;
import com.interviewcoach.security.JwtCookieAuthFilter;
import com.interviewcoach.security.JwtService;
import com.interviewcoach.security.RateLimitFilter;
import com.interviewcoach.security.RedisRateLimiter;
import com.interviewcoach.security.RestAccessDeniedHandler;
import com.interviewcoach.security.RestAuthEntryPoint;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = {AuthController.class, SecurityIntegrationTest.AdminProbeController.class})
@Import({
        SecurityConfig.class,
        TimeConfig.class,
        CookieService.class,
        JwtService.class,
        JwtCookieAuthFilter.class,
        RateLimitFilter.class,
        RestAuthEntryPoint.class,
        RestAccessDeniedHandler.class,
        SecurityIntegrationTest.AdminProbeController.class
})
@EnableConfigurationProperties(AppProperties.class)
@TestPropertySource(properties = {
        "app.jwt.secret=test-secret-at-least-32-characters-long-for-mvc-test",
        "app.jwt.access-ttl-minutes=15",
        "app.jwt.refresh-ttl-days=7",
        "app.cookie.secure=true",
        "app.cookie.same-site=Lax",
        "app.cookie.access-name=access_token",
        "app.cookie.refresh-name=refresh_token",
        "app.cookie.refresh-path=/api/v1/auth",
        "app.cors.allowed-origins=http://localhost:3000",
        "app.auth.require-email-verification-for-features=true",
        "app.auth.argon2-salt-length=16",
        "app.auth.argon2-hash-length=32",
        "app.auth.argon2-parallelism=1",
        "app.auth.argon2-memory-kb=16384",
        "app.auth.argon2-iterations=1",
        "app.auth.verify-token-ttl-hours=24",
        "app.auth.reset-token-ttl-minutes=30",
        "app.storage.provider=local",
        "app.storage.local-dir=./target/test-uploads",
        "app.storage.max-upload-bytes=5242880",
        "app.mail.provider=mock",
        "app.mail.from=no-reply@interviewcoach.local",
        "app.rate-limit.enabled=true",
        "app.rate-limit.auth-per-minute=10",
        "app.rate-limit.api-per-minute=120",
        "app.rate-limit.ai-per-minute=10",
        "app.swagger.enabled=false",
        "app.ai.provider=mock",
        "app.ai.timeout-seconds=20",
        "app.ai.max-retries=2",
        "app.ai.retry-backoff-millis=250",
        "app.realtime.provider=mock"
})
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private RedisRateLimiter rateLimiter;

    @BeforeEach
    void allowRateLimitByDefault() {
        when(rateLimiter.check(anyString(), anyInt()))
                .thenReturn(new RedisRateLimiter.RateLimitDecision(true, 0));
    }

    @Test
    void attachesSecurityHeadersAndReturnsJson401ForUnauthenticatedMe() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(header().string("Permissions-Policy", "camera=(self), microphone=(self), geolocation=()"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"));
    }

    @Test
    void enforcesCsrfAndSetsSecureHttpOnlyCookiesWithAuthScopedRefreshPath() throws Exception {
        // Missing CSRF header -> 403
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ana@example.com\",\"password\":\"StrongPassphrase!1\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // Fetch CSRF cookie
        MvcResult csrfRes = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie xsrfCookie = csrfRes.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();

        UUID id = UuidV7.generate();
        when(authService.login(any(), any())).thenReturn(new AuthService.AuthResult(
                new AuthDtos.UserDto(id, "ana@example.com", "Ana", UserRole.USER, false, Instant.now()),
                "jwt-value", "refresh-value"));

        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ana@example.com\",\"password\":\"StrongPassphrase!1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(false))
                .andReturn();

        List<String> setCookies = loginRes.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(setCookies).anySatisfy(c -> assertThat(c)
                .contains("access_token=jwt-value", "HttpOnly", "Secure", "SameSite=Lax", "Path=/"));
        assertThat(setCookies).anySatisfy(c -> assertThat(c)
                .contains("refresh_token=refresh-value", "HttpOnly", "Secure", "SameSite=Lax", "Path=/api/v1/auth"));

        // Logout clears refresh cookie using the exact same /api/v1/auth path
        MvcResult logoutRes = mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(xsrfCookie, new Cookie("refresh_token", "refresh-value"))
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(logoutRes.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                .anySatisfy(c -> assertThat(c).contains("refresh_token=", "Max-Age=0", "Path=/api/v1/auth"));
    }

    @Test
    void enforcesAdminRbacAndReturns429WhenRateLimited() throws Exception {
        UUID userId = UuidV7.generate();
        String userJwt = jwtService.createAccessToken(userId, UserRole.USER, 0);
        when(userRepository.findAuthStateById(userId)).thenReturn(Optional.of(
                new UserRepository.AuthState(userId, "u@example.com", "U", UserRole.USER, true, 0)));

        mockMvc.perform(get("/api/v1/admin/probe").cookie(new Cookie("access_token", userJwt)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        UUID adminId = UuidV7.generate();
        String adminJwt = jwtService.createAccessToken(adminId, UserRole.ADMIN, 0);
        when(userRepository.findAuthStateById(adminId)).thenReturn(Optional.of(
                new UserRepository.AuthState(adminId, "admin@example.com", "Admin", UserRole.ADMIN, true, 0)));

        mockMvc.perform(get("/api/v1/admin/probe").cookie(new Cookie("access_token", adminJwt)))
                .andExpect(status().isOk());

        when(rateLimiter.check(anyString(), anyInt()))
                .thenReturn(new RedisRateLimiter.RateLimitDecision(false, 25));
        mockMvc.perform(get("/api/v1/admin/probe").cookie(new Cookie("access_token", adminJwt)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "25"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }

    @RestController
    static class AdminProbeController {
        @GetMapping("/api/v1/admin/probe")
        String probe() {
            return "ok";
        }
    }
}
