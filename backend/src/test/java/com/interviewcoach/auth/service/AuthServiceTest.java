package com.interviewcoach.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.interviewcoach.auth.domain.EmailToken;
import com.interviewcoach.auth.domain.EmailTokenPurpose;
import com.interviewcoach.auth.domain.RefreshSession;
import com.interviewcoach.auth.domain.User;
import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.auth.dto.AuthDtos;
import com.interviewcoach.auth.email.MockEmailSender;
import com.interviewcoach.auth.repository.EmailTokenRepository;
import com.interviewcoach.auth.repository.RefreshSessionRepository;
import com.interviewcoach.auth.repository.UserRepository;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.config.AppProperties;
import com.interviewcoach.security.JwtService;
import com.interviewcoach.security.TokenHashUtil;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    private UserRepository userRepository;
    private EmailTokenRepository emailTokenRepository;
    private RefreshSessionRepository refreshSessionRepository;
    private PasswordEncoder passwordEncoder;
    private MockEmailSender emailSender;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        emailTokenRepository = mock(EmailTokenRepository.class);
        refreshSessionRepository = mock(RefreshSessionRepository.class);
        passwordEncoder = new Argon2PasswordEncoder(16, 32, 1, 16384, 1); // fast test params, real Argon2id
        emailSender = new MockEmailSender();
        AppProperties props = new AppProperties(
                new AppProperties.Jwt("this-is-a-strong-test-secret-key-32-bytes!", 15, 7),
                new AppProperties.Cookie(false, "Lax", "access_token", "refresh_token", "/api/v1/auth"),
                new AppProperties.Cors("http://localhost:3000"),
                new AppProperties.Auth(true, 16, 32, 1, 16384, 1, 24, 30),
                new AppProperties.Storage("local", "./target/test-uploads", 5242880, "", "us-east-1", "", "", ""),
                new AppProperties.Mail("mock", "localhost", 1025, "", "", "no-reply@interviewcoach.local"),
                new AppProperties.RateLimit(false, 10, 120, 10),
                new AppProperties.Swagger(false),
                new AppProperties.Ai("mock", "", "", "", 20, 2, 250),
                new AppProperties.Realtime("mock")
        );
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        JwtService jwtService = new JwtService(props, clock);
        authService = new AuthService(userRepository, emailTokenRepository, refreshSessionRepository,
                passwordEncoder, jwtService, emailSender, props, clock);
    }

    @Test
    void registerHashesWithArgon2idSendsVerificationAndAllowsImmediateLogin() {
        when(userRepository.existsByEmailIgnoreCase("ana@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthService.AuthResult result = authService.register(
                new AuthDtos.RegisterRequest("Ana@Example.com", "StrongPassphrase!1", "Ana"), "Mozilla/5.0");

        assertThat(result.user().email()).isEqualTo("ana@example.com");
        assertThat(result.user().emailVerified()).isFalse();
        assertThat(result.accessToken()).isNotBlank();
        assertThat(result.refreshToken()).isNotBlank();
        assertThat(emailSender.getSentEmails()).hasSize(1);
        assertThat(emailSender.getSentEmails().getFirst().type()).isEqualTo("EMAIL_VERIFY");

        verify(userRepository).save(org.mockito.ArgumentMatchers.argThat(
                u -> u.getPasswordHash().startsWith("$argon2id$")));
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByEmailIgnoreCase("ana@example.com")).thenReturn(true);
        assertThatThrownBy(() -> authService.register(
                new AuthDtos.RegisterRequest("ana@example.com", "StrongPassphrase!1", "Ana"), null))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    void loginLocksAccountAfterFiveFailuresAndRunsDummyMatchOnUnknownEmail() {
        when(userRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.login(new AuthDtos.LoginRequest("missing@example.com", "Whatever123!"), null))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.INVALID_CREDENTIALS);

        User user = new User(UuidV7.generate(), "bob@example.com",
                passwordEncoder.encode("CorrectPassphrase1!"), "Bob", UserRole.USER, NOW);
        when(userRepository.findByEmailIgnoreCase("bob@example.com")).thenReturn(Optional.of(user));

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authService.login(new AuthDtos.LoginRequest("bob@example.com", "WrongPass123!"), null))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        }
        assertThat(user.isLocked(NOW)).isTrue();
        assertThatThrownBy(() -> authService.login(new AuthDtos.LoginRequest("bob@example.com", "CorrectPassphrase1!"), null))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.RATE_LIMITED);
    }

    @Test
    void refreshRotatesTokenAndRevokesWholeFamilyOnReuseDetection() {
        UUID userId = UuidV7.generate();
        UUID familyId = UuidV7.generate();
        User user = new User(userId, "ana@example.com", "$argon2id$stub", "Ana", UserRole.USER, NOW);
        String oldRaw = TokenHashUtil.generateOpaqueToken();
        RefreshSession active = new RefreshSession(UuidV7.generate(), userId, familyId,
                TokenHashUtil.sha256Hex(oldRaw), null, NOW.plus(Duration.ofDays(7)), NOW);

        when(refreshSessionRepository.findByTokenHash(TokenHashUtil.sha256Hex(oldRaw)))
                .thenReturn(Optional.of(active));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        AuthService.AuthResult rotated = authService.refresh(oldRaw, "ua");
        assertThat(rotated.refreshToken()).isNotEqualTo(oldRaw);
        assertThat(active.isRevoked()).isTrue();

        // Replaying the revoked token must revoke the entire family.
        assertThatThrownBy(() -> authService.refresh(oldRaw, "ua"))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.UNAUTHORIZED);
        verify(refreshSessionRepository).revokeFamily(eq(familyId), eq(NOW));
    }

    @Test
    void logoutWithExpiredAccessTokenStillRevokesRefreshFamilyAndBumpsVersion() {
        UUID userId = UuidV7.generate();
        UUID familyId = UuidV7.generate();
        String rawRefresh = TokenHashUtil.generateOpaqueToken();
        RefreshSession session = new RefreshSession(UuidV7.generate(), userId, familyId,
                TokenHashUtil.sha256Hex(rawRefresh), null, NOW.plus(Duration.ofDays(7)), NOW);
        User user = new User(userId, "ana@example.com", "$argon2id$stub", "Ana", UserRole.USER, NOW);

        when(refreshSessionRepository.findByTokenHash(TokenHashUtil.sha256Hex(rawRefresh))).thenReturn(Optional.of(session));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        authService.logout(null, rawRefresh);

        verify(refreshSessionRepository).revokeFamily(familyId, NOW);
        assertThat(user.getTokenVersion()).isEqualTo(1);
    }

    @Test
    void verifyEmailAndResetPasswordFlow() {
        UUID userId = UuidV7.generate();
        User user = new User(userId, "ana@example.com", passwordEncoder.encode("OldPassphrase!1"), "Ana", UserRole.USER, NOW);
        String verifyRaw = TokenHashUtil.generateOpaqueToken();
        EmailToken verifyToken = new EmailToken(UuidV7.generate(), userId, EmailTokenPurpose.EMAIL_VERIFY,
                TokenHashUtil.sha256Hex(verifyRaw), NOW.plus(Duration.ofHours(2)), NOW);

        when(emailTokenRepository.findByTokenHashAndPurpose(TokenHashUtil.sha256Hex(verifyRaw), EmailTokenPurpose.EMAIL_VERIFY))
                .thenReturn(Optional.of(verifyToken));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        authService.verifyEmail(verifyRaw);
        assertThat(user.isEmailVerified()).isTrue();
        assertThat(verifyToken.getUsedAt()).isEqualTo(NOW);

        // Forgot password is enumeration-safe for unknown email.
        when(userRepository.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());
        authService.forgotPassword("nobody@example.com");
        assertThat(emailSender.getSentEmails()).isEmpty();

        // Reset password updates hash, bumps tokenVersion, revokes all active refresh sessions.
        String resetRaw = TokenHashUtil.generateOpaqueToken();
        EmailToken resetToken = new EmailToken(UuidV7.generate(), userId, EmailTokenPurpose.PASSWORD_RESET,
                TokenHashUtil.sha256Hex(resetRaw), NOW.plus(Duration.ofMinutes(15)), NOW);
        when(emailTokenRepository.findByTokenHashAndPurpose(TokenHashUtil.sha256Hex(resetRaw), EmailTokenPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(resetToken));

        authService.resetPassword(resetRaw, "NewStrongPassphrase!2");
        assertThat(passwordEncoder.matches("NewStrongPassphrase!2", user.getPasswordHash())).isTrue();
        assertThat(user.getTokenVersion()).isEqualTo(1);
        verify(refreshSessionRepository).revokeAllActiveForUser(userId, NOW);
        verify(emailTokenRepository, never()).deleteAll();
    }
}
