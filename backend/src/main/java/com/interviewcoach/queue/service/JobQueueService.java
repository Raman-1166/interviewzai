package com.interviewcoach.queue.service;

import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.queue.domain.BackgroundJob;
import com.interviewcoach.queue.domain.JobType;
import com.interviewcoach.queue.repository.BackgroundJobRepository;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Transactional outbox + Redis Streams publisher. Jobs are committed atomically to PostgreSQL
 * and pushed to Redis Streams after commit; if Redis is momentarily down, the worker outbox
 * poller republishes pending rows so no job is lost.
 */
@Service
public class JobQueueService {

    public static final String STREAM_KEY = "stream:jobs";
    public static final String CONSUMER_GROUP = "interview-coach-workers";
    private static final Logger log = LoggerFactory.getLogger(JobQueueService.class);

    private final BackgroundJobRepository jobRepository;
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final Clock clock;

    public JobQueueService(
            BackgroundJobRepository jobRepository,
            ObjectProvider<StringRedisTemplate> redisProvider,
            Clock clock
    ) {
        this.jobRepository = jobRepository;
        this.redisProvider = redisProvider;
        this.clock = clock;
    }

    @Transactional
    public BackgroundJob enqueue(UUID userId, JobType jobType, UUID resourceId, Map<String, Object> payload) {
        BackgroundJob job = new BackgroundJob(
                UuidV7.generate(),
                userId,
                jobType,
                resourceId,
                payload,
                (short) 3,
                clock.instant()
        );
        jobRepository.save(job);
        scheduleStreamPublishAfterCommit(job.getId(), jobType);
        return job;
    }

    public boolean publishToStream(UUID jobId, JobType jobType) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return false;
        }
        try {
            RecordId recordId = redis.opsForStream().add(
                    StreamRecords.string(Map.of(
                            "jobId", jobId.toString(),
                            "jobType", jobType.name()
                    )).withStreamKey(STREAM_KEY)
            );
            if (recordId != null) {
                log.info("job_published_to_stream jobId={} jobType={}", jobId, jobType);
                return true;
            }
        } catch (RuntimeException ex) {
            log.warn("job_stream_publish_failed jobId={} cause={}", jobId, ex.getClass().getSimpleName());
        }
        return false;
    }

    private void scheduleStreamPublishAfterCommit(UUID jobId, JobType jobType) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publishToStream(jobId, jobType);
                }
            });
        } else {
            publishToStream(jobId, jobType);
        }
    }
}
