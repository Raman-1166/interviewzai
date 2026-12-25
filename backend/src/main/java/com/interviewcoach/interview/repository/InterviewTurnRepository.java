package com.interviewcoach.interview.repository;

import com.interviewcoach.interview.domain.InterviewTurn;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InterviewTurnRepository extends JpaRepository<InterviewTurn, UUID> {

    List<InterviewTurn> findBySessionIdAndUserIdOrderBySequenceNoAsc(UUID sessionId, UUID userId);

    Optional<InterviewTurn> findByIdAndUserId(UUID id, UUID userId);
}
