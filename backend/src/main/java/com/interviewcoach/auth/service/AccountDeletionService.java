package com.interviewcoach.auth.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.auth.domain.User;
import com.interviewcoach.auth.dto.AuthDtos;
import com.interviewcoach.auth.repository.UserRepository;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes all user-owned data: DB rows cascade from users (including answer_evaluations,
 * interviews, attempts, resumes, tokens, consents, bookmarks, and idempotency keys),
 * Redis cache entries are purged, and stored file keys are queued for async cleanup with
 * user_id = NULL so the cleanup job survives the user cascade.
 */
@Service
public class AccountDeletionService {

    public static final String CONFIRMATION_PHRASE = "DELETE MY ACCOUNT";
    private static final Logger log = LoggerFactory.getLogger(AccountDeletionService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectProvider<JdbcTemplate> jdbcTemplateProvider;
    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AccountDeletionService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            ObjectProvider<JdbcTemplate> jdbcTemplateProvider,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jdbcTemplateProvider = jdbcTemplateProvider;
        this.redisTemplateProvider = redisTemplateProvider;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public void deleteAccount(UUID userId, AuthDtos.DeleteAccountRequest request) {
        if (!CONFIRMATION_PHRASE.equals(request.confirmationText().trim())) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    "Confirmation text must match exactly: " + CONFIRMATION_PHRASE,
                    Map.of("confirmationText", "Type DELETE MY ACCOUNT to confirm."));
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Account not found."));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS, "Password is incorrect.");
        }

        enqueueStorageCleanupIfNeeded(userId);

        // Cascade deletion covers email_tokens, refresh_sessions, consent_records, resumes,
        // resume_skills, resume_projects, interview_sessions, interview_turns,
        // practice_attempts, answer_evaluations, bookmarks, and idempotency_keys.
        userRepository.delete(user);
        userRepository.flush();

        evictUserCaches(userId);
        log.info("account_deleted userId={}", userId);
    }

    private void enqueueStorageCleanupIfNeeded(UUID userId) {
        JdbcTemplate jdbc = jdbcTemplateProvider.getIfAvailable();
        if (jdbc == null) {
            return;
        }
        List<String> keys = new ArrayList<>();
        keys.addAll(jdbc.queryForList(
                "SELECT storage_key FROM resumes WHERE user_id = ? AND storage_key IS NOT NULL",
                String.class, userId));
        keys.addAll(jdbc.queryForList(
                "SELECT audio_storage_key FROM interview_turns WHERE user_id = ? AND audio_storage_key IS NOT NULL",
                String.class, userId));
        if (keys.isEmpty()) {
            return;
        }
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(Map.of("storageKeys", keys));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize storage cleanup payload", e);
        }
        // user_id is intentionally NULL so this job survives ON DELETE CASCADE on users.
        jdbc.update("""
                INSERT INTO background_jobs (id, user_id, job_type, payload, status, run_after, created_at, updated_at)
                VALUES (?, NULL, 'ACCOUNT_DELETION_CLEANUP', CAST(? AS jsonb), 'PENDING', ?, ?, ?)
                """, UuidV7.generate(), payloadJson, java.sql.Timestamp.from(clock.instant()),
                java.sql.Timestamp.from(clock.instant()), java.sql.Timestamp.from(clock.instant()));
    }

    private void evictUserCaches(UUID userId) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.delete(List.of(
                    "dashboard:summary:" + userId,
                    "resume:active:" + userId,
                    "bookmarks:keys:" + userId
            ));
        } catch (RuntimeException ex) {
            log.warn("redis_evict_after_account_delete_failed cause={}", ex.getClass().getSimpleName());
        }
    }
}
