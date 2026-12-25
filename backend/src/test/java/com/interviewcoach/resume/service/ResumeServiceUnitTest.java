package com.interviewcoach.resume.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.interviewcoach.auth.domain.UserRole;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.config.AppProperties;
import com.interviewcoach.queue.domain.BackgroundJob;
import com.interviewcoach.queue.domain.JobType;
import com.interviewcoach.queue.service.JobQueueService;
import com.interviewcoach.resume.domain.Resume;
import com.interviewcoach.resume.parse.ResumeFileValidator;
import com.interviewcoach.resume.repository.ResumeProjectRepository;
import com.interviewcoach.resume.repository.ResumeRepository;
import com.interviewcoach.resume.repository.ResumeSkillRepository;
import com.interviewcoach.security.EmailVerifiedGuard;
import com.interviewcoach.security.UserPrincipal;
import com.interviewcoach.storage.FileStorageService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class ResumeServiceUnitTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    private static AppProperties props() {
        return new AppProperties(
                new AppProperties.Jwt("a-very-strong-test-secret-key-with-at-least-32-bytes", 15, 7),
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
    }

    @Test
    void uploadBlocksUnverifiedUsersAndEnqueuesParseForVerifiedUsers() {
        ResumeRepository resumeRepo = mock(ResumeRepository.class);
        FileStorageService storage = mock(FileStorageService.class);
        JobQueueService queue = mock(JobQueueService.class);
        ResumeCacheService cache = mock(ResumeCacheService.class);
        AppProperties p = props();

        ResumeService service = new ResumeService(
                resumeRepo,
                mock(ResumeSkillRepository.class),
                mock(ResumeProjectRepository.class),
                new ResumeFileValidator(p),
                storage,
                queue,
                cache,
                new EmailVerifiedGuard(p),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        MockMultipartFile file = new MockMultipartFile("file", "cv.pdf", "application/pdf", "%PDF-1.4 ok".getBytes());
        UserPrincipal unverified = new UserPrincipal(UuidV7.generate(), "u@e.com", "U", UserRole.USER, false, 0);
        assertThatThrownBy(() -> service.upload(unverified, file))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED);
        verify(storage, never()).store(any(), any(), any());

        UserPrincipal verified = new UserPrincipal(UuidV7.generate(), "v@e.com", "V", UserRole.USER, true, 0);
        UUID jobId = UuidV7.generate();
        when(queue.enqueue(eq(verified.id()), eq(JobType.RESUME_PARSE), any(), any()))
                .thenReturn(new BackgroundJob(jobId, verified.id(), JobType.RESUME_PARSE, null, Map.of(), (short) 3, NOW));

        var accepted = service.upload(verified, file);
        assertThat(accepted.jobId()).isEqualTo(jobId);
        verify(storage).store(any(), any(), eq("application/pdf"));
        verify(resumeRepo).deactivateAllForUser(verified.id(), NOW);
        verify(cache).invalidateUser(verified.id());

        // Delete queues STORAGE_CLEANUP with user_id = NULL so it survives account deletion
        Resume existing = new Resume(accepted.resumeId(), verified.id(), "cv.pdf", "application/pdf",
                11, "resumes/" + accepted.resumeId() + ".pdf", "a".repeat(64), true, NOW);
        when(resumeRepo.findByIdAndUserId(accepted.resumeId(), verified.id())).thenReturn(Optional.of(existing));

        service.delete(verified.id(), accepted.resumeId());
        verify(queue).enqueue(eq(null), eq(JobType.STORAGE_CLEANUP), eq(accepted.resumeId()), any());
        verify(resumeRepo).delete(existing);
    }
}
