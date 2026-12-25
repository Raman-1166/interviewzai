package com.interviewcoach.resume;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.auth.repository.UserRepository;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.config.AppProperties;
import com.interviewcoach.config.SecurityConfig;
import com.interviewcoach.config.TimeConfig;
import com.interviewcoach.resume.domain.ResumeItemSource;
import com.interviewcoach.resume.domain.ResumeParseStatus;
import com.interviewcoach.resume.domain.SkillCategory;
import com.interviewcoach.resume.dto.ResumeDtos;
import com.interviewcoach.resume.service.ResumeService;
import com.interviewcoach.resume.web.ResumeController;
import com.interviewcoach.security.CookieService;
import com.interviewcoach.security.EmailVerifiedGuard;
import com.interviewcoach.security.JwtCookieAuthFilter;
import com.interviewcoach.security.JwtService;
import com.interviewcoach.security.RateLimitFilter;
import com.interviewcoach.security.RedisRateLimiter;
import com.interviewcoach.security.RestAccessDeniedHandler;
import com.interviewcoach.security.RestAuthEntryPoint;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = ResumeController.class)
@Import({
        SecurityConfig.class,
        TimeConfig.class,
        CookieService.class,
        JwtService.class,
        JwtCookieAuthFilter.class,
        RateLimitFilter.class,
        RestAuthEntryPoint.class,
        RestAccessDeniedHandler.class,
        EmailVerifiedGuard.class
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
class ResumeControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private ResumeService resumeService;
    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private RedisRateLimiter rateLimiter;

    private String unverifiedJwt;
    private String verifiedJwt;

    @BeforeEach
    void setUp() {
        when(rateLimiter.check(anyString(), anyInt()))
                .thenReturn(new RedisRateLimiter.RateLimitDecision(true, 0));

        UUID unvId = UuidV7.generate();
        unverifiedJwt = jwtService.createAccessToken(unvId, UserRole.USER, 0);
        when(userRepository.findAuthStateById(unvId)).thenReturn(Optional.of(
                new UserRepository.AuthState(unvId, "u1@example.com", "U1", UserRole.USER, false, 0)));

        UUID verId = UuidV7.generate();
        verifiedJwt = jwtService.createAccessToken(verId, UserRole.USER, 0);
        when(userRepository.findAuthStateById(verId)).thenReturn(Optional.of(
                new UserRepository.AuthState(verId, "u2@example.com", "U2", UserRole.USER, true, 0)));
    }

    @Test
    void blocksUnverifiedUploadWith403AndAllowsVerifiedWith202() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "cv.pdf", "application/pdf", "%PDF-1.4 sample".getBytes());
        Cookie xsrf = new Cookie("XSRF-TOKEN", "csrf-val-123");

        // Unauthenticated -> 401
        mockMvc.perform(multipart("/api/v1/resumes").file(file).cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());

        // Missing CSRF -> 403
        mockMvc.perform(multipart("/api/v1/resumes").file(file).cookie(new Cookie("access_token", verifiedJwt)))
                .andExpect(status().isForbidden());

        // Unverified email -> 403 EMAIL_NOT_VERIFIED
        when(resumeService.upload(any(), any()))
                .thenThrow(new ApiException(ErrorCode.EMAIL_NOT_VERIFIED, "Please verify your email address."));
        mockMvc.perform(multipart("/api/v1/resumes").file(file)
                        .cookie(new Cookie("access_token", unverifiedJwt), xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));

        // Verified email -> 202 Accepted
        UUID resumeId = UuidV7.generate();
        UUID jobId = UuidV7.generate();
        org.mockito.Mockito.doReturn(
                        new ResumeDtos.UploadAcceptedDto(resumeId, jobId, ResumeParseStatus.PENDING, "cv.pdf"))
                .when(resumeService).upload(any(), any());
        mockMvc.perform(multipart("/api/v1/resumes").file(file)
                        .cookie(new Cookie("access_token", verifiedJwt), xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.resumeId").value(resumeId.toString()))
                .andExpect(jsonPath("$.parseStatus").value("PENDING"));
    }

    @Test
    void addsSkillWithCsrfAndValidatesBody() throws Exception {
        UUID resumeId = UuidV7.generate();
        UUID skillId = UuidV7.generate();
        Cookie xsrf = new Cookie("XSRF-TOKEN", "csrf-val-456");
        when(resumeService.addSkill(any(), any(), any()))
                .thenReturn(new ResumeDtos.SkillDto(skillId, "Java", SkillCategory.LANGUAGE, ResumeItemSource.USER_ADDED));

        mockMvc.perform(post("/api/v1/resumes/" + resumeId + "/skills")
                        .cookie(new Cookie("access_token", verifiedJwt), xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Java\",\"category\":\"LANGUAGE\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("USER_ADDED"));
    }
}
