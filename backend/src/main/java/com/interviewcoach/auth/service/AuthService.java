package com.interviewcoach.auth.service;

import com.interviewcoach.auth.domain.EmailToken;
import com.interviewcoach.auth.domain.EmailTokenPurpose;
import com.interviewcoach.auth.domain.RefreshSession;
import com.interviewcoach.auth.domain.User;
import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.auth.dto.AuthDtos;
import com.interviewcoach.auth.email.EmailSender;
import com.interviewcoach.auth.repository.EmailTokenRepository;
import com.interviewcoach.auth.repository.RefreshSessionRepository;
import com.interviewcoach.auth.repository.UserRepository;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.config.AppProperties;
import com.interviewcoach.security.JwtService;
import com.interviewcoach.security.PasswordPolicy;
import com.interviewcoach.security.TokenHashUtil;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int MAX_FAILED_LOGINS = 5;
    private static final long LOCK_MINUTES = 15L;

    private final UserRepository userRepository;
    private final EmailTokenRepository emailTokenRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailSender emailSender;
    private final AppProperties properties;
    private final Clock clock;

    private volatile String dummyPasswordHash;

    public AuthService(
            UserRepository userRepository,
            EmailTokenRepository emailTokenRepository,
            RefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            EmailSender emailSender,
            AppProperties properties,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.emailTokenRepository = emailTokenRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.emailSender = emailSender;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public AuthResult register(AuthDtos.RegisterRequest request, String userAgent) {
        String email = normalizeEmail(request.email());
        PasswordPolicy.validate(request.password());

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(ErrorCode.CONFLICT, "An account with this email already exists.");
        }

        Instant now = clock.instant();
        User user = new User(
                UuidV7.generate(),
                email,
                passwordEncoder.encode(request.password()),
                request.displayName().trim(),
                UserRole.USER,
                now
        );
        userRepository.save(user);

        String verifyToken = issueEmailToken(user.getId(), EmailTokenPurpose.EMAIL_VERIFY,
                Duration.ofHours(properties.auth().verifyTokenTtlHours()), now);
        emailSender.sendVerificationEmail(user.getEmail(), user.getDisplayName(), verifyToken);

        AuthResult result = issueSessionTokens(user, UuidV7.generate(), userAgent, now);
        log.info("auth_user_registered userId={}", user.getId());
        return result;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult login(AuthDtos.LoginRequest request, String userAgent) {
        String email = normalizeEmail(request.email());
        Instant now = clock.instant();

        Optional<User> userOpt = userRepository.findByEmailIgnoreCase(email);
        if (userOpt.isEmpty()) {
            // Execute Argon2 verification against a dummy hash to reduce timing enumeration.
            passwordEncoder.matches(request.password(), getDummyHash());
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password.");
        }

        User user = userOpt.get();
        if (user.isLocked(now)) {
            throw new ApiException(ErrorCode.RATE_LIMITED, "Account temporarily locked due to failed attempts. Try again later.");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            user.recordFailedLogin(now, MAX_FAILED_LOGINS, LOCK_MINUTES);
            userRepository.save(user);
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password.");
        }

        user.resetLoginFailures(now);
        userRepository.save(user);
        AuthResult result = issueSessionTokens(user, UuidV7.generate(), userAgent, now);
        log.info("auth_login_succeeded userId={}", user.getId());
        return result;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult refresh(String rawRefreshToken, String userAgent) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Refresh token is missing.");
        }
        Instant now = clock.instant();
        String hash = TokenHashUtil.sha256Hex(rawRefreshToken);
        RefreshSession existing = refreshSessionRepository.findByTokenHash(hash)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Invalid refresh session."));

        if (existing.isRevoked()) {
            // Token reuse detected: revoke the entire family to contain theft.
            refreshSessionRepository.revokeFamily(existing.getFamilyId(), now);
            log.warn("auth_refresh_reuse_detected userId={} familyId={}", existing.getUserId(), existing.getFamilyId());
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Refresh session revoked. Please sign in again.");
        }
        if (existing.isExpired(now)) {
            existing.revoke(now);
            refreshSessionRepository.save(existing);
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Refresh session expired. Please sign in again.");
        }

        User user = userRepository.findById(existing.getUserId())
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Account no longer exists."));

        String newRawRefresh = TokenHashUtil.generateOpaqueToken();
        RefreshSession replacement = new RefreshSession(
                UuidV7.generate(),
                user.getId(),
                existing.getFamilyId(),
                TokenHashUtil.sha256Hex(newRawRefresh),
                TokenHashUtil.sha256Hex(userAgent),
                now.plus(Duration.ofDays(properties.jwt().refreshTtlDays())),
                now
        );
        refreshSessionRepository.save(replacement);
        existing.revokeAndReplace(replacement.getId(), now);
        refreshSessionRepository.save(existing);

        String accessToken = jwtService.createAccessToken(user.getId(), user.getRole(), user.getTokenVersion());
        return new AuthResult(toDto(user), accessToken, newRawRefresh);
    }

    @Transactional
    public void logout(UUID userId, String rawRefreshToken) {
        Instant now = clock.instant();
        UUID resolvedUserId = userId;
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            Optional<RefreshSession> sessionOpt = refreshSessionRepository.findByTokenHash(TokenHashUtil.sha256Hex(rawRefreshToken));
            if (sessionOpt.isPresent()) {
                RefreshSession session = sessionOpt.get();
                refreshSessionRepository.revokeFamily(session.getFamilyId(), now);
                if (resolvedUserId == null) {
                    resolvedUserId = session.getUserId();
                }
            }
        }
        if (resolvedUserId != null) {
            userRepository.findById(resolvedUserId).ifPresent(user -> {
                user.bumpTokenVersion(now);
                userRepository.save(user);
            });
            log.info("auth_logout_completed userId={}", resolvedUserId);
        }
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        Instant now = clock.instant();
        String hash = TokenHashUtil.sha256Hex(rawToken);
        EmailToken token = emailTokenRepository.findByTokenHashAndPurpose(hash, EmailTokenPurpose.EMAIL_VERIFY)
                .orElseThrow(() -> new ApiException(ErrorCode.VALIDATION_ERROR, "Verification link is invalid or expired."));
        if (!token.isUsable(now)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Verification link is invalid or expired.");
        }
        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Account not found."));
        token.markUsed(now);
        emailTokenRepository.save(token);
        if (!user.isEmailVerified()) {
            user.markEmailVerified(now);
            userRepository.save(user);
        }
        log.info("auth_email_verified userId={}", user.getId());
    }

    @Transactional
    public void resendVerification(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Account not found."));
        if (user.isEmailVerified()) {
            return;
        }
        Instant now = clock.instant();
        String token = issueEmailToken(user.getId(), EmailTokenPurpose.EMAIL_VERIFY,
                Duration.ofHours(properties.auth().verifyTokenTtlHours()), now);
        emailSender.sendVerificationEmail(user.getEmail(), user.getDisplayName(), token);
    }

    @Transactional
    public void forgotPassword(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        Instant now = clock.instant();
        // Enumeration-safe: silently return when no account matches.
        userRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
            String token = issueEmailToken(user.getId(), EmailTokenPurpose.PASSWORD_RESET,
                    Duration.ofMinutes(properties.auth().resetTokenTtlMinutes()), now);
            emailSender.sendPasswordResetEmail(user.getEmail(), user.getDisplayName(), token);
            log.info("auth_password_reset_requested userId={}", user.getId());
        });
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        PasswordPolicy.validate(newPassword);
        Instant now = clock.instant();
        String hash = TokenHashUtil.sha256Hex(rawToken);
        EmailToken token = emailTokenRepository.findByTokenHashAndPurpose(hash, EmailTokenPurpose.PASSWORD_RESET)
                .orElseThrow(() -> new ApiException(ErrorCode.VALIDATION_ERROR, "Reset link is invalid or expired."));
        if (!token.isUsable(now)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Reset link is invalid or expired.");
        }

        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Account not found."));
        token.markUsed(now);
        emailTokenRepository.save(token);
        user.setPasswordHash(passwordEncoder.encode(newPassword), now);
        user.resetLoginFailures(now);
        user.bumpTokenVersion(now);
        userRepository.save(user);
        refreshSessionRepository.revokeAllActiveForUser(user.getId(), now);
        log.info("auth_password_reset_completed userId={}", user.getId());
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserDto me(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Account not found."));
        return toDto(user);
    }

    private String issueEmailToken(UUID userId, EmailTokenPurpose purpose, Duration ttl, Instant now) {
        emailTokenRepository.invalidateActiveTokens(userId, purpose, now);
        String raw = TokenHashUtil.generateOpaqueToken();
        EmailToken entity = new EmailToken(
                UuidV7.generate(),
                userId,
                purpose,
                TokenHashUtil.sha256Hex(raw),
                now.plus(ttl),
                now
        );
        emailTokenRepository.save(entity);
        return raw;
    }

    private AuthResult issueSessionTokens(User user, UUID familyId, String userAgent, Instant now) {
        String rawRefresh = TokenHashUtil.generateOpaqueToken();
        RefreshSession session = new RefreshSession(
                UuidV7.generate(),
                user.getId(),
                familyId,
                TokenHashUtil.sha256Hex(rawRefresh),
                TokenHashUtil.sha256Hex(userAgent),
                now.plus(Duration.ofDays(properties.jwt().refreshTtlDays())),
                now
        );
        refreshSessionRepository.save(session);
        String accessToken = jwtService.createAccessToken(user.getId(), user.getRole(), user.getTokenVersion());
        return new AuthResult(toDto(user), accessToken, rawRefresh);
    }

    private String getDummyHash() {
        String cached = dummyPasswordHash;
        if (cached == null) {
            cached = passwordEncoder.encode(TokenHashUtil.generateOpaqueToken());
            dummyPasswordHash = cached;
        }
        return cached;
    }

    public static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    public static AuthDtos.UserDto toDto(User user) {
        return new AuthDtos.UserDto(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole(),
                user.isEmailVerified(),
                user.getCreatedAt()
        );
    }

    public record AuthResult(AuthDtos.UserDto user, String accessToken, String refreshToken) {
    }
}
