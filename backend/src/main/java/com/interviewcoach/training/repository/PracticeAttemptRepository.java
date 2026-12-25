package com.interviewcoach.training.repository;

import com.interviewcoach.training.domain.PracticeAttempt;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PracticeAttemptRepository extends JpaRepository<PracticeAttempt, UUID> {

    Optional<PracticeAttempt> findByIdAndUserId(UUID id, UUID userId);

    Page<PracticeAttempt> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    List<PracticeAttempt> findByUserIdAndQuestionIdOrderByAttemptNumberDesc(UUID userId, UUID questionId);

    @Query("SELECT COALESCE(MAX(p.attemptNumber), 0) FROM PracticeAttempt p WHERE p.userId = :userId AND p.questionId = :questionId")
    int findMaxAttemptNumberByQuestion(@Param("userId") UUID userId, @Param("questionId") UUID questionId);

    @Query("SELECT COALESCE(MAX(p.attemptNumber), 0) FROM PracticeAttempt p WHERE p.userId = :userId AND p.sourceTurnId = :sourceTurnId")
    int findMaxAttemptNumberBySourceTurn(@Param("userId") UUID userId, @Param("sourceTurnId") UUID sourceTurnId);
}
