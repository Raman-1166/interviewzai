package com.interviewcoach.idempotency;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, UUID> {

    Optional<IdempotencyKey> findByUserIdAndScopeAndIdempotencyKey(
            UUID userId, IdempotencyScope scope, String idempotencyKey);
}
