package com.interviewcoach.common.id;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class UuidV7Test {

    @Test
    void generatesRfc9562Version7Variant2IdsWithRecentTimestamp() {
        long before = Instant.now().toEpochMilli();
        UUID id = UuidV7.generate();
        long after = Instant.now().toEpochMilli();

        assertThat(id.version()).isEqualTo(7);
        assertThat(id.variant()).isEqualTo(2);
        assertThat(UuidV7.extractEpochMillis(id)).isBetween(before, after + 5);
    }

    @Test
    void generatesMonotonicUniqueIdsInBurst() {
        List<UUID> ids = new ArrayList<>(5000);
        for (int i = 0; i < 5000; i++) {
            ids.add(UuidV7.generate());
        }
        assertThat(Set.copyOf(ids)).hasSize(5000);
        for (int i = 1; i < ids.size(); i++) {
            assertThat(ids.get(i).compareTo(ids.get(i - 1))).isGreaterThan(0);
        }
    }

    @Test
    void generatesUniqueIdsAcrossThreads() throws InterruptedException {
        int threads = 8;
        int perThread = 1000;
        Set<UUID> seen = ConcurrentHashMap.newKeySet();
        CountDownLatch latch = new CountDownLatch(threads);
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int t = 0; t < threads; t++) {
                pool.submit(() -> {
                    try {
                        for (int i = 0; i < perThread; i++) {
                            seen.add(UuidV7.generate());
                        }
                    } finally {
                        latch.countDown();
                    }
                });
            }
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        }
        assertThat(seen).hasSize(threads * perThread);
    }
}
