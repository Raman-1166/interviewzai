package com.hrroundtrainer.ratelimit;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory token bucket limiter. Each key has its own bucket that refills evenly every minute.
 * State is per backend instance; a shared store can replace this class later without API changes.
 */
@Component
public class RateLimiter {

    private static final int MAX_BUCKETS = 50_000;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public Decision tryAcquire(String key, int permitsPerMinute) {
        if (permitsPerMinute <= 0) {
            return Decision.permit();
        }
        if (buckets.size() >= MAX_BUCKETS && !buckets.containsKey(key)) {
            // Protect memory. Oldest counters are dropped; clients simply get a fresh bucket.
            buckets.clear();
        }
        Bucket bucket = buckets.computeIfAbsent(key, ignored -> newBucket(permitsPerMinute));
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            return Decision.permit();
        }
        long waitSeconds = Math.max(1, (probe.getNanosToWaitForRefill() + 999_999_999L) / 1_000_000_000L);
        return new Decision(false, waitSeconds);
    }

    /**
     * Drops all counters. Used by tests.
     */
    public void reset() {
        buckets.clear();
    }

    private Bucket newBucket(int permitsPerMinute) {
        Bandwidth limit = Bandwidth.builder()
                .capacity(permitsPerMinute)
                .refillGreedy(permitsPerMinute, Duration.ofMinutes(1))
                .build();
        return Bucket.builder().addLimit(limit).build();
    }

    public record Decision(boolean allowed, long retryAfterSeconds) {
        static Decision permit() {
            return new Decision(true, 0);
        }
    }
}
