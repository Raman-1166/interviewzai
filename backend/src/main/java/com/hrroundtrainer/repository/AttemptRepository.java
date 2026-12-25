package com.hrroundtrainer.repository;

import com.hrroundtrainer.domain.Attempt;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Every finder is scoped by user id, so one user can never read another user's attempts.
 */
public interface AttemptRepository extends JpaRepository<Attempt, Long> {

    @EntityGraph(attributePaths = "question")
    Page<Attempt> findByUserIdOrderByCreatedAtDescIdDesc(long userId, Pageable pageable);

    @EntityGraph(attributePaths = "question")
    Optional<Attempt> findByIdAndUserId(long id, long userId);

    @Query("select a from Attempt a join fetch a.question where a.user.id = :userId "
            + "order by a.createdAt asc, a.id asc")
    List<Attempt> findAllByUserIdWithQuestion(@Param("userId") long userId);
}
