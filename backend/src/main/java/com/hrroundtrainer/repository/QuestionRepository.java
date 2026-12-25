package com.hrroundtrainer.repository;

import com.hrroundtrainer.domain.Question;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    List<Question> findAllByOrderByCategoryAscIdAsc();

    List<Question> findByCategoryIgnoreCaseOrderByIdAsc(String category);

    @Query("select q.category as category, count(q) as count from Question q "
            + "group by q.category order by q.category asc")
    List<CategoryCount> countByCategory();
}
