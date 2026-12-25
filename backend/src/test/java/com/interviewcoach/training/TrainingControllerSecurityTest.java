package com.interviewcoach.training;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.auth.repository.UserRepository;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.config.AppProperties;
import com.interviewcoach.config.SecurityConfig;
import com.interviewcoach.config.TimeConfig;
import com.interviewcoach.idempotency.IdempotencyService;
import com.interviewcoach.interview.domain.InputMode;
import com.interviewcoach.security.CookieService;
import com.interviewcoach.security.JwtCookieAuthFilter;
import com.interviewcoach.security.JwtService;
import com.interviewcoach.security.RateLimitFilter;
import com.interviewcoach.security.RedisRateLimiter;
import com.interviewcoach.security.RestAccessDeniedHandler;
import com.interviewcoach.security.RestAuthEntryPoint;
import com.interviewcoach.training.dto.TrainingDtos;
import com.interviewcoach.training.service.TrainingService;
import com.interviewcoach.training.web.TrainingController;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = TrainingController.class)
@Import({
        SecurityConfig.class,
        TimeConfig.class,
        CookieService.class,
        JwtService.class,
        JwtCookieAuthFilter.class,
        RateLimitFilter.class,
        RestAuthEntryPoint.class,
        RestAccessDeniedHandler.class
})
@EnableConfigurationProperties(AppProperties.class)
@TestPropertySource(properties = {
        "app.jwt.secret=test-secret-at-least-32-characters-long-for-mvc-test",
        "app.jwt.access-ttl-minutes=15",
        "app.jwt.refresh-ttl-days=7",
        "app.cookie.secure=false",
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
class TrainingControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private TrainingService trainingService;
    @MockitoBean
    private IdempotencyService idempotencyService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private RedisRateLimiter rateLimiter;

    private String jwt;

    @BeforeEach
    void setUp() {
        when(rateLimiter.check(anyString(), anyInt()))
                .thenReturn(new RedisRateLimiter.RateLimitDecision(true, 0));
        UUID userId = UuidV7.generate();
        jwt = jwtService.createAccessToken(userId, UserRole.USER, 0);
        when(userRepository.findAuthStateById(userId)).thenReturn(Optional.of(
                new UserRepository.AuthState(userId, "u@e.com", "User", UserRole.USER, false, 0)));
    }

    @Test
    void enforcesAuthCsrfAndAllowsIdempotentSubmitAndDelete() throws Exception {
        UUID qId = UuidV7.generate();
        UUID attemptId = UuidV7.generate();
        Cookie xsrf = new Cookie("XSRF-TOKEN", "csrf-training-123");

        mockMvc.perform(post("/api/v1/training/attempts")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionId\":\"" + qId + "\",\"answerText\":\"hi\",\"inputMode\":\"TEXT\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/training/attempts")
                        .cookie(new Cookie("access_token", jwt))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionId\":\"" + qId + "\",\"answerText\":\"hi\",\"inputMode\":\"TEXT\"}"))
                .andExpect(status().isForbidden());

        TrainingDtos.TrainingAttemptDto dto = new TrainingDtos.TrainingAttemptDto(
                attemptId, qId, "Q", null, null, null, 1, "hi", InputMode.TEXT, 1, 10, null, Instant.now());
        when(idempotencyService.execute(any(), any(), any(), any(), anyInt(), any(), any()))
                .thenReturn(ResponseEntity.status(HttpStatus.CREATED).body(dto));

        mockMvc.perform(post("/api/v1/training/attempts")
                        .cookie(new Cookie("access_token", jwt), xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .header("Idempotency-Key", "train-idem-12345")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionId\":\"" + qId + "\",\"answerText\":\"hi\",\"inputMode\":\"TEXT\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(attemptId.toString()));

        mockMvc.perform(delete("/api/v1/training/attempts/" + attemptId)
                        .cookie(new Cookie("access_token", jwt), xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent());
    }
}
