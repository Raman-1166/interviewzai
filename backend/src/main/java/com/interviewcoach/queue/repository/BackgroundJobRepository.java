package com.interviewcoach.queue.repository;

import com.interviewcoach.queue.domain.BackgroundJob;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BackgroundJobRepository extends JpaRepository<BackgroundJob, UUID> {

    @Query(value = """
            SELECT * FROM background_jobs
            WHERE status IN ('PENDING', 'FAILED')
              AND run_after <= :now
            ORDER BY run_after ASC, created_at ASC
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<BackgroundJob> lockReadyJobs(@Param("now") Instant now, @Param("limit") int limit);

    @Query(value = """
            SELECT * FROM background_jobs
            WHERE id = :id
              AND status IN ('PENDING', 'QUEUED', 'FAILED')
              AND run_after <= :now
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<BackgroundJob> lockClaimableById(@Param("id") UUID id, @Param("now") Instant now);
}
