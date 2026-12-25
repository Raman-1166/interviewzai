package com.hrroundtrainer.ratelimit;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterTest {

    private final RateLimiter rateLimiter = new RateLimiter();

    @Test
    void allowsRequestsUpToTheLimitThenBlocks() {
        assertThat(rateLimiter.tryAcquire("ip:1.2.3.4", 2).allowed()).isTrue();
        assertThat(rateLimiter.tryAcquire("ip:1.2.3.4", 2).allowed()).isTrue();

        RateLimiter.Decision blocked = rateLimiter.tryAcquire("ip:1.2.3.4", 2);

        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.retryAfterSeconds()).isBetween(1L, 60L);
    }

    @Test
    void keepsSeparateCountersPerKey() {
        assertThat(rateLimiter.tryAcquire("user:1", 1).allowed()).isTrue();
        assertThat(rateLimiter.tryAcquire("user:1", 1).allowed()).isFalse();

        assertThat(rateLimiter.tryAcquire("user:2", 1).allowed()).isTrue();
    }

    @Test
    void resetClearsAllCounters() {
        rateLimiter.tryAcquire("user:1", 1);
        assertThat(rateLimiter.tryAcquire("user:1", 1).allowed()).isFalse();

        rateLimiter.reset();

        assertThat(rateLimiter.tryAcquire("user:1", 1).allowed()).isTrue();
    }

    @Test
    void nonPositiveLimitMeansUnlimited() {
        assertThat(rateLimiter.tryAcquire("user:1", 0).allowed()).isTrue();
        assertThat(rateLimiter.tryAcquire("user:1", 0).allowed()).isTrue();
    }
}
