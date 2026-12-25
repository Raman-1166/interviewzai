package com.interviewcoach.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RedisRateLimiterTest {

    @SuppressWarnings("unchecked")
    @Test
    void usesRedisLuaDecisionWhenAvailable() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(redis);
        when(redis.execute(any(RedisScript.class), anyList(), any(), any()))
                .thenReturn(List.of(1L, 59_000L))
                .thenReturn(List.of(0L, 42_100L));

        RedisRateLimiter limiter = new RedisRateLimiter(provider, Clock.fixed(Instant.parse("2026-12-25T10:00:00Z"), ZoneOffset.UTC));
        assertThat(limiter.check("rl:auth:127.0.0.1", 10).allowed()).isTrue();
        RedisRateLimiter.RateLimitDecision blocked = limiter.check("rl:auth:127.0.0.1", 10);
        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.retryAfterSeconds()).isEqualTo(43L);
    }

    @SuppressWarnings("unchecked")
    @Test
    void fallsBackToLocalWindowWhenRedisFails() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(redis);
        when(redis.execute(any(RedisScript.class), anyList(), any(), any()))
                .thenThrow(new RuntimeException("Redis down"));

        RedisRateLimiter limiter = new RedisRateLimiter(provider, Clock.fixed(Instant.parse("2026-12-25T10:00:00Z"), ZoneOffset.UTC));
        assertThat(limiter.check("rl:auth:1.2.3.4", 2).allowed()).isTrue();
        assertThat(limiter.check("rl:auth:1.2.3.4", 2).allowed()).isTrue();
        RedisRateLimiter.RateLimitDecision blocked = limiter.check("rl:auth:1.2.3.4", 2);
        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.retryAfterSeconds()).isPositive();
    }
}
