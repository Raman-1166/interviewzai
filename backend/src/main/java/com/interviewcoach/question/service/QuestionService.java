package com.interviewcoach.question.service;

import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.question.domain.Question;
import com.interviewcoach.question.domain.QuestionDifficulty;
import com.interviewcoach.question.dto.QuestionDtos;
import com.interviewcoach.question.repository.QuestionRepository;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuestionService {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;

    private final QuestionRepository questionRepository;
    private final QuestionCacheService cacheService;

    public QuestionService(QuestionRepository questionRepository, QuestionCacheService cacheService) {
        this.questionRepository = questionRepository;
        this.cacheService = cacheService;
    }

    @Transactional(readOnly = true)
    public PageResponse<QuestionDtos.QuestionDto> listActiveQuestions(
            String query,
            String category,
            QuestionDifficulty difficulty,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        String normQ = normalize(query);
        String normCat = normalize(category);
        String diffKey = difficulty == null ? "" : difficulty.name();
        String cacheKey = "q=" + normQ + "|cat=" + normCat + "|diff=" + diffKey + "|p=" + safePage + "|s=" + safeSize;

        return cacheService.getOrLoadPage(cacheKey, () -> {
            PageRequest pageable = PageRequest.of(
                    safePage,
                    safeSize,
                    Sort.by(Sort.Order.asc("category"), Sort.Order.asc("createdAt"), Sort.Order.asc("id"))
            );
            Page<Question> result = questionRepository.findAll(
                    QuestionSpecifications.filter(normQ, normCat, difficulty, Boolean.TRUE),
                    pageable
            );
            return PageResponse.from(result.map(QuestionService::toDto));
        });
    }

    @Transactional(readOnly = true)
    public List<QuestionDtos.CategoryCountDto> listCategories() {
        return cacheService.getOrLoadCategories(() ->
                questionRepository.findActiveCategoryCounts().stream()
                        .map(c -> new QuestionDtos.CategoryCountDto(c.category(), c.count()))
                        .toList());
    }

    @Transactional(readOnly = true)
    public QuestionDtos.QuestionDto getActiveQuestion(UUID id) {
        Question question = questionRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Question not found."));
        return toDto(question);
    }

    public static QuestionDtos.QuestionDto toDto(Question q) {
        return new QuestionDtos.QuestionDto(
                q.getId(),
                q.getCategory(),
                q.getDifficulty(),
                q.getQuestionText(),
                q.getEvaluationHint(),
                q.getTags()
        );
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
