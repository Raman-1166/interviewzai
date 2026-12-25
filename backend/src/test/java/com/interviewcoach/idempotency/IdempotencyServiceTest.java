package com.interviewcoach.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

class IdempotencyServiceTest {

    record SampleResponse(String id, int amount) {
    }

    @Test
    void replaysSamePayloadRejectsConflictsAndSupportsRetryAfterFailure() {
        IdempotencyKeyRepository repo = mock(IdempotencyKeyRepository.class);
        AtomicReference<IdempotencyKey> stored = new AtomicReference<>();
        when(repo.save(any(IdempotencyKey.class))).thenAnswer(inv -> {
            stored.set(inv.getArgument(0));
            return stored.get();
        });
        when(repo.saveAndFlush(any(IdempotencyKey.class))).thenAnswer(inv -> {
            stored.set(inv.getArgument(0));
            return stored.get();
        });
        when(repo.findByUserIdAndScopeAndIdempotencyKey(any(), any(), any()))
                .thenAnswer(inv -> Optional.ofNullable(stored.get()));

        Clock clock = Clock.fixed(Instant.parse("2026-12-25T10:00:00Z"), ZoneOffset.UTC);
        IdempotencyService service = new IdempotencyService(repo, new ObjectMapper(), clock);
        UUID userId = UuidV7.generate();
        AtomicInteger calls = new AtomicInteger();

        // Missing & invalid key
        assertThatThrownBy(() -> IdempotencyService.validateKey("  "))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.MISSING_HEADER);
        assertThatThrownBy(() -> IdempotencyService.validateKey("bad key!"))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.VALIDATION_ERROR);

        // First call executes (also proving PAYMENT_CHECKOUT scope works)
        ResponseEntity<SampleResponse> first = service.execute(
                userId, IdempotencyScope.PAYMENT_CHECKOUT, "idem-key-12345",
                Map.of("plan", "pro"), 201, SampleResponse.class,
                () -> new SampleResponse("ord-" + calls.incrementAndGet(), 1999));
        assertThat(first.getStatusCode().value()).isEqualTo(201);
        assertThat(first.getBody().id()).isEqualTo("ord-1");

        // Exact retry replays without re-running action
        ResponseEntity<SampleResponse> replay = service.execute(
                userId, IdempotencyScope.PAYMENT_CHECKOUT, "idem-key-12345",
                Map.of("plan", "pro"), 201, SampleResponse.class,
                () -> new SampleResponse("ord-" + calls.incrementAndGet(), 1999));
        assertThat(replay.getHeaders().getFirst("Idempotency-Replayed")).isEqualTo("true");
        assertThat(replay.getBody().id()).isEqualTo("ord-1");
        assertThat(calls.get()).isEqualTo(1);

        // Same key with different payload -> 409 IDEMPOTENCY_CONFLICT
        assertThatThrownBy(() -> service.execute(
                userId, IdempotencyScope.PAYMENT_CHECKOUT, "idem-key-12345",
                Map.of("plan", "enterprise"), 201, SampleResponse.class,
                () -> new SampleResponse("ord-x", 9999)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.IDEMPOTENCY_CONFLICT);

        // IN_PROGRESS blocks duplicate concurrent call
        stored.get().restart("hash", clock.instant().plusSeconds(3600), clock.instant());
        assertThatThrownBy(() -> service.execute(
                userId, IdempotencyScope.PAYMENT_CHECKOUT, "idem-key-12345",
                Map.of("plan", "pro"), 201, SampleResponse.class,
                () -> new SampleResponse("ord-x", 1)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.IDEMPOTENCY_CONFLICT);

        // FAILED allows retry
        stored.get().markFailed(clock.instant());
        ResponseEntity<SampleResponse> retried = service.execute(
                userId, IdempotencyScope.PAYMENT_CHECKOUT, "idem-key-12345",
                Map.of("plan", "pro"), 201, SampleResponse.class,
                () -> new SampleResponse("ord-retried", 1999));
        assertThat(retried.getBody().id()).isEqualTo("ord-retried");
    }
}
