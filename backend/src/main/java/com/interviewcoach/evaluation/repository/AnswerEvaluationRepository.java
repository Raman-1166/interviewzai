package com.interviewcoach.evaluation.repository;

import com.interviewcoach.evaluation.domain.AnswerEvaluation;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnswerEvaluationRepository extends JpaRepository<AnswerEvaluation, UUID> {

    List<AnswerEvaluation> findByTurnIdInAndUserId(Collection<UUID> turnIds, UUID userId);

    List<AnswerEvaluation> findByAttemptIdInAndUserId(Collection<UUID> attemptIds, UUID userId);

    Optional<AnswerEvaluation> findByTurnIdAndUserId(UUID turnId, UUID userId);

    Optional<AnswerEvaluation> findByAttemptIdAndUserId(UUID attemptId, UUID userId);
}
