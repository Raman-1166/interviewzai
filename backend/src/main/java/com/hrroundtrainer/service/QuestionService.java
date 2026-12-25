package com.hrroundtrainer.service;

import com.hrroundtrainer.domain.Question;
import com.hrroundtrainer.dto.response.CategoryResponse;
import com.hrroundtrainer.dto.response.QuestionResponse;
import com.hrroundtrainer.repository.QuestionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class QuestionService {

    private final QuestionRepository questionRepository;

    public QuestionService(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    /**
     * Lists questions. With a blank category all questions are returned; otherwise only the matching category.
     * An unknown category returns an empty list.
     */
    @Transactional(readOnly = true)
    public List<QuestionResponse> list(String category) {
        List<Question> questions;
        if (category == null || category.isBlank()) {
            questions = questionRepository.findAllByOrderByCategoryAscIdAsc();
        } else {
            questions = questionRepository.findByCategoryIgnoreCaseOrderByIdAsc(category.trim());
        }
        return questions.stream().map(QuestionService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listCategories() {
        return questionRepository.countByCategory().stream()
                .map(count -> new CategoryResponse(count.getCategory(), count.getCount()))
                .toList();
    }

    private static QuestionResponse toResponse(Question question) {
        return new QuestionResponse(question.getId(), question.getCategory(), question.getQuestionText());
    }
}
