package com.interviewcoach.bookmark.repository;

import com.interviewcoach.bookmark.domain.Bookmark;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookmarkRepository extends JpaRepository<Bookmark, UUID> {

    Optional<Bookmark> findByIdAndUserId(UUID id, UUID userId);

    List<Bookmark> findAllByUserId(UUID userId);

    Page<Bookmark> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Page<Bookmark> findByUserIdAndQuestionIdIsNotNullOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Page<Bookmark> findByUserIdAndTurnIdIsNotNullOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Page<Bookmark> findByUserIdAndAttemptIdIsNotNullOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    boolean existsByUserIdAndQuestionId(UUID userId, UUID questionId);

    boolean existsByUserIdAndTurnId(UUID userId, UUID turnId);

    boolean existsByUserIdAndAttemptId(UUID userId, UUID attemptId);
}
