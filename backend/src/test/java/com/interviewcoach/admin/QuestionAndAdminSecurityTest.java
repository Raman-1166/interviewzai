package com.interviewcoach.admin;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewcoach.admin.service.AdminQuestionService;
import com.interviewcoach.admin.web.AdminController;
import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.auth.repository.UserRepository;
import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.config.AppProperties;
import com.interviewcoach.config.SecurityConfig;
import com.interviewcoach.config.TimeConfig;
import com.interviewcoach.question.domain.QuestionDifficulty;
import com.interviewcoach.question.dto.QuestionDtos;
import com.interviewcoach.question.service.QuestionService;
import com.interviewcoach.question.web.QuestionController;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {QuestionController.class, AdminController.class})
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
class QuestionAndAdminSecurityTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private QuestionService questionService;
    @MockitoBean
    private AdminQuestionService adminQuestionService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private RedisRateLimiter rateLimiter;

    private String userJwt;
    private String adminJwt;

    @BeforeEach
    void setUp() {
        when(rateLimiter.check(anyString(), anyInt()))
                .thenReturn(new RedisRateLimiter.RateLimitDecision(true, 0));

        UUID userId = UuidV7.generate();
        userJwt = jwtService.createAccessToken(userId, UserRole.USER, 0);
        when(userRepository.findAuthStateById(userId)).thenReturn(Optional.of(
                new UserRepository.AuthState(userId, "u@example.com", "User", UserRole.USER, false, 0)));

        UUID adminId = UuidV7.generate();
        adminJwt = jwtService.createAccessToken(adminId, UserRole.ADMIN, 0);
        when(userRepository.findAuthStateById(adminId)).thenReturn(Optional.of(
                new UserRepository.AuthState(adminId, "admin@example.com", "Admin", UserRole.ADMIN, true, 0)));
    }

    @Test
    void authenticatedUserCanBrowseQuestionsButCannotAccessAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/questions")).andExpect(status().isUnauthorized());

        when(questionService.listActiveQuestions(any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, false, false));

        mockMvc.perform(get("/api/v1/questions").cookie(new Cookie("access_token", userJwt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0));

        mockMvc.perform(get("/api/v1/admin/questions").cookie(new Cookie("access_token", userJwt)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void adminCanCreateAndDeleteWithCsrfAndGetsValidationErrors() throws Exception {
        Cookie xsrf = new Cookie("XSRF-TOKEN", "csrf-token-value-123");
        UUID qId = UuidV7.generate();
        when(adminQuestionService.create(any(), any())).thenReturn(new QuestionDtos.AdminQuestionDto(
                qId, "Leadership", QuestionDifficulty.MEDIUM, "How do you mentor junior engineers?",
                "Focus on feedback", List.of("mentorship"), true, qId, Instant.now(), Instant.now()));

        // Missing CSRF rejected
        mockMvc.perform(post("/api/v1/admin/questions")
                        .cookie(new Cookie("access_token", adminJwt))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"Leadership\",\"difficulty\":\"MEDIUM\",\"questionText\":\"How do you mentor junior engineers?\"}"))
                .andExpect(status().isForbidden());

        // Valid create
        mockMvc.perform(post("/api/v1/admin/questions")
                        .cookie(new Cookie("access_token", adminJwt), xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"Leadership\",\"difficulty\":\"MEDIUM\",\"questionText\":\"How do you mentor junior engineers?\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(qId.toString()));

        // Validation failure
        mockMvc.perform(post("/api/v1/admin/questions")
                        .cookie(new Cookie("access_token", adminJwt), xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"\",\"questionText\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.category").exists())
                .andExpect(jsonPath("$.fieldErrors.difficulty").exists())
                .andExpect(jsonPath("$.fieldErrors.questionText").exists());

        // Delete
        mockMvc.perform(delete("/api/v1/admin/questions/" + qId)
                        .cookie(new Cookie("access_token", adminJwt), xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent());
    }
}
