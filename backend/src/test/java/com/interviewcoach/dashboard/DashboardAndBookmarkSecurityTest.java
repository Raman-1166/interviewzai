package com.interviewcoach.dashboard;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.auth.repository.UserRepository;
import com.interviewcoach.bookmark.domain.BookmarkType;
import com.interviewcoach.bookmark.dto.BookmarkDtos;
import com.interviewcoach.bookmark.service.BookmarkService;
import com.interviewcoach.bookmark.web.BookmarkController;
import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.config.AppProperties;
import com.interviewcoach.config.SecurityConfig;
import com.interviewcoach.config.TimeConfig;
import com.interviewcoach.dashboard.dto.DashboardDtos;
import com.interviewcoach.dashboard.service.DashboardService;
import com.interviewcoach.dashboard.service.HistoryService;
import com.interviewcoach.dashboard.web.DashboardController;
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

@WebMvcTest(controllers = {DashboardController.class, BookmarkController.class})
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
class DashboardAndBookmarkSecurityTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private DashboardService dashboardService;
    @MockitoBean
    private HistoryService historyService;
    @MockitoBean
    private BookmarkService bookmarkService;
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
                new UserRepository.AuthState(userId, "u@e.com", "U", UserRole.USER, true, 0)));
    }

    @Test
    void protectsDashboardHistoryAndBookmarksWithAuthAndCsrf() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/summary")).andExpect(status().isUnauthorized());

        when(dashboardService.getSummary(any())).thenReturn(new DashboardDtos.DashboardSummaryDto(
                1, 1, 2, 12, 1, true, 5, 1, "COMPLETED",
                new DashboardDtos.DimensionAveragesDto(null, null, null, null, null, null),
                null, null, List.of(), List.of(), true));
        mockMvc.perform(get("/api/v1/dashboard/summary").cookie(new Cookie("access_token", jwt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.containsDemoScores").value(true));

        when(historyService.search(any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, false, false));
        mockMvc.perform(get("/api/v1/history?q=java&type=INTERVIEW").cookie(new Cookie("access_token", jwt)))
                .andExpect(status().isOk());

        UUID qId = UuidV7.generate();
        UUID bmId = UuidV7.generate();
        Cookie xsrf = new Cookie("XSRF-TOKEN", "csrf-bm-123");
        mockMvc.perform(post("/api/v1/bookmarks")
                        .cookie(new Cookie("access_token", jwt))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionId\":\"" + qId + "\"}"))
                .andExpect(status().isForbidden());

        when(bookmarkService.create(any(), any())).thenReturn(new BookmarkDtos.BookmarkDto(
                bmId, BookmarkType.QUESTION, qId, "Tell me about yourself.", "Intro", null, false, null, Instant.now()));
        mockMvc.perform(post("/api/v1/bookmarks")
                        .cookie(new Cookie("access_token", jwt), xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionId\":\"" + qId + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(bmId.toString()));

        mockMvc.perform(delete("/api/v1/bookmarks/" + bmId)
                        .cookie(new Cookie("access_token", jwt), xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent());
    }
}
