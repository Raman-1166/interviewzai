package com.interviewcoach.security;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/**
 * Distributed atomic Redis rate limiter (safe across stateless replicas) with a bounded
 * local fallback when Redis is unreachable so brute-force auth protection stays active.
 */
@Service
public class RedisRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);
    private static final long WINDOW_MILLIS = 60_000L;
    private static final int LOCAL_MAP_MAX_KEYS = 20_000;

    private static final DefaultRedisScript<List> FIXED_WINDOW_SCRIPT;

    static {
        FIXED_WINDOW_SCRIPT = new DefaultRedisScript<>();
        FIXED_WINDOW_SCRIPT.setResultType(List.class);
        FIXED_WINDOW_SCRIPT.setScriptText("""
                local current = redis.call('INCR', KEYS[1])
                if current == 1 then
                    redis.call('PEXPIRE', KEYS[1], ARGV[2])
                end
                local ttl = redis.call('PTTL', KEYS[1])
                if current > tonumber(ARGV[1]) then
                    return {0, math.max(ttl, 1000)}
                end
                return {1, math.max(ttl, 0)}
                """);
    }

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final Clock clock;
    private final ConcurrentHashMap<String, LocalWindow> localFallback = new ConcurrentHashMap<>();

    public RedisRateLimiter(ObjectProvider<StringRedisTemplate> redisTemplateProvider, Clock clock) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.clock = clock;
    }

    public RateLimitDecision check(String key, int limitPerMinute) {
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis != null) {
            try {
                @SuppressWarnings("unchecked")
                List<Number> result = redis.execute(
                        FIXED_WINDOW_SCRIPT,
                        List.of(key),
                        String.valueOf(limitPerMinute),
                        String.valueOf(WINDOW_MILLIS)
                );
                if (result != null && result.size() == 2) {
                    boolean allowed = result.get(0).longValue() == 1L;
                    long retryAfterSeconds = Math.max(1L, (result.get(1).longValue() + 999L) / 1000L);
                    return new RateLimitDecision(allowed, allowed ? 0L : retryAfterSeconds);
                }
            } catch (RuntimeException ex) {
                log.warn("redis_rate_limit_unavailable_using_local_fallback cause={}", ex.getClass().getSimpleName());
            }
        }
        return checkLocal(key, limitPerMinute);
    }

    private RateLimitDecision checkLocal(String key, int limitPerMinute) {
        long now = clock.millis();
        if (localFallback.size() > LOCAL_MAP_MAX_KEYS) {
            localFallback.entrySet().removeIf(entry -> now >= entry.getValue().expiresAtMillis);
        }
        LocalWindow window = localFallback.compute(key, (k, existing) -> {
            if (existing == null || now >= existing.expiresAtMillis) {
                return new LocalWindow(now + WINDOW_MILLIS);
            }
            return existing;
        });
        int count = window.counter.incrementAndGet();
        if (count > limitPerMinute) {
            long remainingMs = Math.max(1000L, window.expiresAtMillis - now);
            return new RateLimitDecision(false, (remainingMs + 999L) / 1000L);
        }
        return new RateLimitDecision(true, 0L);
    }

    private static final class LocalWindow {
        final long expiresAtMillis;
        final AtomicInteger counter = new AtomicInteger(0);

        LocalWindow(long expiresAtMillis) {
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    public record RateLimitDecision(boolean allowed, long retryAfterSeconds) {
    }
}
