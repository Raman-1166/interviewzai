package com.hrroundtrainer.service;

import com.hrroundtrainer.domain.Question;
import com.hrroundtrainer.dto.response.CategoryResponse;
import com.hrroundtrainer.dto.response.QuestionResponse;
import com.hrroundtrainer.repository.CategoryCount;
import com.hrroundtrainer.repository.QuestionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QuestionServiceTest {

    @Mock
    private QuestionRepository questionRepository;

    private QuestionService questionService;

    @BeforeEach
    void setUp() {
        questionService = new QuestionService(questionRepository);
    }

    private static Question question(long id, String category, String text) {
        Question question = new Question(category, text);
        ReflectionTestUtils.setField(question, "id", id);
        return question;
    }

    private static CategoryCount count(String category, long count) {
        return new CategoryCount() {
            @Override
            public String getCategory() {
                return category;
            }

            @Override
            public long getCount() {
                return count;
            }
        };
    }

    @Test
    void listWithoutCategoryReturnsAllQuestionsInRepositoryOrder() {
        when(questionRepository.findAllByOrderByCategoryAscIdAsc()).thenReturn(List.of(
                question(6L, "Behavioural (STAR)", "Describe a time you failed. What did you learn?"),
                question(1L, "Introduction", "Tell me about yourself.")));

        List<QuestionResponse> result = questionService.list(null);

        assertThat(result).containsExactly(
                new QuestionResponse(6L, "Behavioural (STAR)", "Describe a time you failed. What did you learn?"),
                new QuestionResponse(1L, "Introduction", "Tell me about yourself."));
        verify(questionRepository).findAllByOrderByCategoryAscIdAsc();
    }

    @Test
    void listWithBlankCategoryReturnsAllQuestions() {
        when(questionRepository.findAllByOrderByCategoryAscIdAsc())
                .thenReturn(List.of(question(1L, "Introduction", "Tell me about yourself.")));

        List<QuestionResponse> result = questionService.list("   ");

        assertThat(result).hasSize(1);
        verify(questionRepository).findAllByOrderByCategoryAscIdAsc();
        verifyNoMoreInteractions(questionRepository);
    }

    @Test
    void listWithCategoryTrimsInputAndFilters() {
        when(questionRepository.findByCategoryIgnoreCaseOrderByIdAsc("Introduction"))
                .thenReturn(List.of(question(1L, "Introduction", "Tell me about yourself.")));

        List<QuestionResponse> result = questionService.list("  Introduction  ");

        assertThat(result).containsExactly(
                new QuestionResponse(1L, "Introduction", "Tell me about yourself."));
    }

    @Test
    void listWithUnknownCategoryReturnsEmptyList() {
        when(questionRepository.findByCategoryIgnoreCaseOrderByIdAsc("Unknown")).thenReturn(List.of());

        assertThat(questionService.list("Unknown")).isEmpty();
    }

    @Test
    void listCategoriesMapsProjectionToResponses() {
        when(questionRepository.countByCategory()).thenReturn(List.of(
                count("Behavioural (STAR)", 5),
                count("Career & Goals", 5),
                count("Introduction", 5)));

        List<CategoryResponse> result = questionService.listCategories();

        assertThat(result).containsExactly(
                new CategoryResponse("Behavioural (STAR)", 5),
                new CategoryResponse("Career & Goals", 5),
                new CategoryResponse("Introduction", 5));
    }

    @Test
    void listCategoriesReturnsEmptyListWhenThereAreNoQuestions() {
        when(questionRepository.countByCategory()).thenReturn(List.of());

        assertThat(questionService.listCategories()).isEmpty();
    }
}
