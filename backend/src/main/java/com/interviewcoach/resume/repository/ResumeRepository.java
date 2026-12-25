package com.interviewcoach.resume.repository;

import com.interviewcoach.resume.domain.Resume;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ResumeRepository extends JpaRepository<Resume, UUID> {

    Optional<Resume> findByIdAndUserId(UUID id, UUID userId);

    Optional<Resume> findByUserIdAndActiveTrue(UUID userId);

    List<Resume> findByUserIdOrderByCreatedAtDesc(UUID userId);

    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("UPDATE Resume r SET r.active = false, r.updatedAt = :now WHERE r.userId = :userId AND r.active = true")
    int deactivateAllForUser(@Param("userId") UUID userId, @Param("now") Instant now);
}
