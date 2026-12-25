package com.interviewcoach.question.repository;

import com.interviewcoach.question.domain.Question;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionRepository extends JpaRepository<Question, UUID>, JpaSpecificationExecutor<Question> {

    Optional<Question> findByIdAndActiveTrue(UUID id);

    @Query("SELECT COUNT(q) > 0 FROM Question q WHERE LOWER(q.questionText) = LOWER(:text)")
    boolean existsByQuestionTextIgnoreCase(@Param("text") String text);

    @Query("SELECT COUNT(q) > 0 FROM Question q WHERE LOWER(q.questionText) = LOWER(:text) AND q.id <> :id")
    boolean existsByQuestionTextIgnoreCaseAndIdNot(@Param("text") String text, @Param("id") UUID id);

    @Query("""
            SELECT new com.interviewcoach.question.repository.QuestionRepository$CategoryCount(
                q.category, COUNT(q)
            )
            FROM Question q
            WHERE q.active = true
            GROUP BY q.category
            ORDER BY q.category ASC
            """)
    List<CategoryCount> findActiveCategoryCounts();

    List<Question> findByActiveTrueOrderByCategoryAscCreatedAtAsc();

    record CategoryCount(String category, long count) {
    }
}
