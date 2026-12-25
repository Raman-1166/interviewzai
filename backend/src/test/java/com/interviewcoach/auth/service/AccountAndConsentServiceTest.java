package com.interviewcoach.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.auth.domain.ConsentRecord;
import com.interviewcoach.auth.domain.ConsentType;
import com.interviewcoach.auth.domain.User;
import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.auth.dto.AuthDtos;
import com.interviewcoach.auth.repository.ConsentRecordRepository;
import com.interviewcoach.auth.repository.UserRepository;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AccountAndConsentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    @SuppressWarnings("unchecked")
    @Test
    void deleteAccountValidatesPhraseAndPasswordQueuesCleanupWithNullUserIdAndEvictsCache() {
        UserRepository userRepo = mock(UserRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);
        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        when(jdbcProvider.getIfAvailable()).thenReturn(jdbc);
        when(redisProvider.getIfAvailable()).thenReturn(redis);

        PasswordEncoder encoder = new Argon2PasswordEncoder(16, 32, 1, 16384, 1);
        UUID userId = UuidV7.generate();
        User user = new User(userId, "ana@example.com", encoder.encode("CorrectPass!1"), "Ana", UserRole.USER, NOW);
        when(userRepo.findById(userId)).thenReturn(Optional.of(user));
        when(jdbc.queryForList(contains("FROM resumes"), eq(String.class), eq(userId)))
                .thenReturn(List.of("resumes/uuid-1.pdf"));
        when(jdbc.queryForList(contains("FROM interview_turns"), eq(String.class), eq(userId)))
                .thenReturn(List.of());

        AccountDeletionService service = new AccountDeletionService(
                userRepo, encoder, jdbcProvider, redisProvider, new ObjectMapper(), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThatThrownBy(() -> service.deleteAccount(userId,
                new AuthDtos.DeleteAccountRequest("CorrectPass!1", "wrong phrase")))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.VALIDATION_ERROR);

        assertThatThrownBy(() -> service.deleteAccount(userId,
                new AuthDtos.DeleteAccountRequest("WrongPass!1", AccountDeletionService.CONFIRMATION_PHRASE)))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.INVALID_CREDENTIALS);

        service.deleteAccount(userId,
                new AuthDtos.DeleteAccountRequest("CorrectPass!1", AccountDeletionService.CONFIRMATION_PHRASE));

        verify(jdbc).update(contains("VALUES (?, NULL, 'ACCOUNT_DELETION_CLEANUP'"),
                any(UUID.class), contains("resumes/uuid-1.pdf"),
                any(Timestamp.class), any(Timestamp.class), any(Timestamp.class));
        verify(userRepo).delete(user);
        verify(userRepo).flush();
        verify(redis).delete(anyList());
    }

    @Test
    void consentServiceRecordsBrowserSpeechDisclosureAndReturnsLatestStatus() {
        ConsentRecordRepository repo = mock(ConsentRecordRepository.class);
        UUID userId = UuidV7.generate();
        ConsentRecord older = new ConsentRecord(UuidV7.generate(), userId, ConsentType.BROWSER_SPEECH_DISCLOSURE, "v1", false, NOW.minusSeconds(60));
        ConsentRecord newer = new ConsentRecord(UuidV7.generate(), userId, ConsentType.BROWSER_SPEECH_DISCLOSURE, "v1", true, NOW);
        when(repo.findByUserIdOrderByGrantedAtDesc(userId)).thenReturn(List.of(newer, older));
        when(repo.findFirstByUserIdAndConsentTypeOrderByGrantedAtDesc(userId, ConsentType.BROWSER_SPEECH_DISCLOSURE))
                .thenReturn(Optional.of(newer));

        ConsentService service = new ConsentService(repo, Clock.fixed(NOW, ZoneOffset.UTC));
        List<AuthDtos.ConsentStatusDto> result = service.recordConsents(userId, List.of(
                new AuthDtos.ConsentItemRequest(ConsentType.BROWSER_SPEECH_DISCLOSURE, "v1", true)));

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().granted()).isTrue();
        assertThat(service.hasActiveConsent(userId, ConsentType.BROWSER_SPEECH_DISCLOSURE)).isTrue();
    }
}
