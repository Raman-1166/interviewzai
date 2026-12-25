package com.interviewcoach.queue.service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Worker-profile poller consuming Redis Streams with consumer group XREADGROUP/XACK
 * and falling back to PostgreSQL FOR UPDATE SKIP LOCKED polling if Redis is unavailable.
 */
@Component
@Profile("worker")
@EnableScheduling
public class RedisStreamConsumerWorker {

    private static final Logger log = LoggerFactory.getLogger(RedisStreamConsumerWorker.class);

    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final JobWorkerProcessor processor;
    private final String consumerName = "consumer-" + UUID.randomUUID().toString().substring(0, 8);
    private volatile boolean groupInitialized = false;

    public RedisStreamConsumerWorker(
            ObjectProvider<StringRedisTemplate> redisProvider,
            JobWorkerProcessor processor
    ) {
        this.redisProvider = redisProvider;
        this.processor = processor;
    }

    @Scheduled(fixedDelay = 1500L)
    public void pollStream() {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            processor.processNextReadyBatch(5);
            return;
        }
        try {
            ensureConsumerGroup(redis);
            @SuppressWarnings("unchecked")
            List<MapRecord<String, Object, Object>> records = redis.opsForStream().read(
                    Consumer.from(JobQueueService.CONSUMER_GROUP, consumerName),
                    StreamReadOptions.empty().count(5).block(Duration.ofMillis(500)),
                    StreamOffset.create(JobQueueService.STREAM_KEY, ReadOffset.lastConsumed())
            );
            if (records == null || records.isEmpty()) {
                return;
            }
            for (MapRecord<String, Object, Object> record : records) {
                Object rawId = record.getValue().get("jobId");
                if (rawId != null) {
                    processor.processById(UUID.fromString(rawId.toString()));
                }
                redis.opsForStream().acknowledge(JobQueueService.STREAM_KEY, JobQueueService.CONSUMER_GROUP, record.getId());
            }
        } catch (RuntimeException ex) {
            log.warn("redis_stream_poll_fallback_to_db cause={}", ex.getClass().getSimpleName());
            processor.processNextReadyBatch(5);
        }
    }

    @Scheduled(fixedDelay = 10_000L)
    public void sweepOutboxAndRetries() {
        // Reclaims PENDING/FAILED DB jobs whose Redis publish failed or retry backoff elapsed.
        processor.processNextReadyBatch(10);
    }

    private void ensureConsumerGroup(StringRedisTemplate redis) {
        if (groupInitialized) {
            return;
        }
        try {
            redis.opsForStream().createGroup(JobQueueService.STREAM_KEY, ReadOffset.from("0-0"), JobQueueService.CONSUMER_GROUP);
        } catch (RuntimeException ignored) {
            // Group already exists (BUSYGROUP) or stream already initialized.
        }
        groupInitialized = true;
    }
}
