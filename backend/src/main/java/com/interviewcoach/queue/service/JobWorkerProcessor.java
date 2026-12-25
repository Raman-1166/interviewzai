package com.interviewcoach.queue.service;

import com.interviewcoach.common.logging.PiiMasker;
import com.interviewcoach.queue.domain.BackgroundJob;
import com.interviewcoach.queue.domain.JobStatus;
import com.interviewcoach.queue.domain.JobType;
import com.interviewcoach.queue.repository.BackgroundJobRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobWorkerProcessor {

    private static final Logger log = LoggerFactory.getLogger(JobWorkerProcessor.class);
    private static final long BASE_BACKOFF_SECONDS = 30L;
    private static final long MAX_BACKOFF_SECONDS = 900L;

    private final BackgroundJobRepository jobRepository;
    private final Map<JobType, JobHandler> handlers = new EnumMap<>(JobType.class);
    private final Clock clock;
    private final String workerId;
    private final Counter completedCounter;
    private final Counter retryCounter;
    private final Counter dlqCounter;

    public JobWorkerProcessor(
            BackgroundJobRepository jobRepository,
            List<JobHandler> registeredHandlers,
            ObjectProvider<MeterRegistry> meterRegistryProvider,
            Clock clock
    ) {
        this.jobRepository = jobRepository;
        for (JobHandler handler : registeredHandlers) {
            this.handlers.put(handler.jobType(), handler);
        }
        this.clock = clock;
        this.workerId = "worker-" + UUID.randomUUID().toString().substring(0, 8);
        MeterRegistry registry = meterRegistryProvider.getIfAvailable();
        this.completedCounter = registry != null ? registry.counter("jobs.completed.total") : null;
        this.retryCounter = registry != null ? registry.counter("jobs.retries.total") : null;
        this.dlqCounter = registry != null ? registry.counter("jobs.dlq.total") : null;
    }

    @Transactional
    public boolean processById(UUID jobId) {
        Instant now = clock.instant();
        Optional<BackgroundJob> jobOpt = jobRepository.lockClaimableById(jobId, now);
        if (jobOpt.isEmpty()) {
            return false;
        }
        executeClaimed(jobOpt.get(), now);
        return true;
    }

    @Transactional
    public int processNextReadyBatch(int limit) {
        Instant now = clock.instant();
        List<BackgroundJob> jobs = jobRepository.lockReadyJobs(now, limit);
        for (BackgroundJob job : jobs) {
            executeClaimed(job, now);
        }
        return jobs.size();
    }

    private void executeClaimed(BackgroundJob job, Instant now) {
        JobHandler handler = handlers.get(job.getJobType());
        if (handler == null) {
            job.forceDeadLetter("No handler registered for " + job.getJobType(), now);
            jobRepository.save(job);
            if (dlqCounter != null) {
                dlqCounter.increment();
            }
            log.error("job_dead_letter_no_handler jobId={} jobType={}", job.getId(), job.getJobType());
            return;
        }

        job.markProcessing(workerId, now);
        jobRepository.save(job);
        try {
            handler.handle(job);
            job.markCompleted(clock.instant());
            jobRepository.save(job);
            if (completedCounter != null) {
                completedCounter.increment();
            }
            log.info("job_completed jobId={} jobType={} attempts={}",
                    job.getId(), job.getJobType(), job.getAttemptCount());
        } catch (RuntimeException ex) {
            String safeError = PiiMasker.mask(ex.getClass().getSimpleName() + ": "
                    + (ex.getMessage() == null ? "execution failed" : ex.getMessage()));
            Instant nextRun = now.plus(computeBackoff(job.getAttemptCount()));
            job.markFailedOrDeadLetter(safeError, clock.instant(), nextRun);
            jobRepository.save(job);
            if (job.getStatus() == JobStatus.DEAD_LETTER) {
                if (dlqCounter != null) {
                    dlqCounter.increment();
                }
                log.error("job_dead_letter jobId={} jobType={} attempts={}",
                        job.getId(), job.getJobType(), job.getAttemptCount());
            } else {
                if (retryCounter != null) {
                    retryCounter.increment();
                }
                log.warn("job_failed_scheduled_retry jobId={} jobType={} attempts={}",
                        job.getId(), job.getJobType(), job.getAttemptCount());
            }
        }
    }

    public static Duration computeBackoff(int attemptCount) {
        int exponent = Math.max(0, attemptCount - 1);
        long seconds = Math.min(MAX_BACKOFF_SECONDS, BASE_BACKOFF_SECONDS * (1L << Math.min(exponent, 5)));
        return Duration.ofSeconds(seconds);
    }
}
