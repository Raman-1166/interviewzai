package com.interviewcoach.queue.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.queue.domain.BackgroundJob;
import com.interviewcoach.queue.domain.JobStatus;
import com.interviewcoach.queue.domain.JobType;
import com.interviewcoach.queue.repository.BackgroundJobRepository;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class JobWorkerProcessorTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    @SuppressWarnings("unchecked")
    @Test
    void executesHandlerRetriesWithPiiRedactedErrorAndMovesToDeadLetter() {
        BackgroundJobRepository repo = mock(BackgroundJobRepository.class);
        ObjectProvider<MeterRegistry> meterProvider = mock(ObjectProvider.class);
        when(meterProvider.getIfAvailable()).thenReturn(null);

        JobHandler cleanupHandler = mock(JobHandler.class);
        when(cleanupHandler.jobType()).thenReturn(JobType.ACCOUNT_DELETION_CLEANUP);

        JobWorkerProcessor processor = new JobWorkerProcessor(
                repo, List.of(cleanupHandler), meterProvider, Clock.fixed(NOW, ZoneOffset.UTC));

        // 1. Success with null userId (survives user cascade delete)
        BackgroundJob okJob = new BackgroundJob(UuidV7.generate(), null, JobType.ACCOUNT_DELETION_CLEANUP,
                null, Map.of("storageKeys", List.of("a.pdf")), (short) 2, NOW);
        when(repo.lockClaimableById(okJob.getId(), NOW)).thenReturn(Optional.of(okJob));
        assertThat(processor.processById(okJob.getId())).isTrue();
        assertThat(okJob.getStatus()).isEqualTo(JobStatus.COMPLETED);

        // 2. Failure -> FAILED (retry) -> DEAD_LETTER on maxAttempts, PII scrubbed
        BackgroundJob failingJob = new BackgroundJob(UuidV7.generate(), null, JobType.ACCOUNT_DELETION_CLEANUP,
                null, Map.of(), (short) 2, NOW);
        when(repo.lockClaimableById(failingJob.getId(), NOW)).thenReturn(Optional.of(failingJob));
        doThrow(new RuntimeException("error for owner@example.com secret=xyz")).when(cleanupHandler).handle(failingJob);

        processor.processById(failingJob.getId());
        assertThat(failingJob.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(failingJob.getLastError()).contains("[REDACTED_EMAIL]").contains("secret=[REDACTED]");
        assertThat(failingJob.getRunAfter()).isEqualTo(NOW.plus(Duration.ofSeconds(30)));

        processor.processById(failingJob.getId());
        assertThat(failingJob.getStatus()).isEqualTo(JobStatus.DEAD_LETTER);

        // 3. Unregistered handler -> DEAD_LETTER immediately
        BackgroundJob orphan = new BackgroundJob(UuidV7.generate(), UUID.randomUUID(), JobType.SESSION_REPORT,
                UUID.randomUUID(), Map.of(), (short) 3, NOW);
        when(repo.lockClaimableById(orphan.getId(), NOW)).thenReturn(Optional.of(orphan));
        processor.processById(orphan.getId());
        assertThat(orphan.getStatus()).isEqualTo(JobStatus.DEAD_LETTER);
    }

    @Test
    void computesExponentialBackoffCappedAtFifteenMinutes() {
        assertThat(JobWorkerProcessor.computeBackoff(1)).isEqualTo(Duration.ofSeconds(30));
        assertThat(JobWorkerProcessor.computeBackoff(2)).isEqualTo(Duration.ofSeconds(60));
        assertThat(JobWorkerProcessor.computeBackoff(3)).isEqualTo(Duration.ofSeconds(120));
        assertThat(JobWorkerProcessor.computeBackoff(10)).isEqualTo(Duration.ofSeconds(900));
    }
}
