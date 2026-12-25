package com.hrroundtrainer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrroundtrainer.ai.AiFeedbackService;
import com.hrroundtrainer.ai.AiProviderException;
import com.hrroundtrainer.ai.FeedbackResult;
import com.hrroundtrainer.domain.Attempt;
import com.hrroundtrainer.domain.Question;
import com.hrroundtrainer.domain.User;
import com.hrroundtrainer.dto.request.CreateAttemptRequest;
import com.hrroundtrainer.dto.response.AttemptResponse;
import com.hrroundtrainer.dto.response.AttemptSummaryResponse;
import com.hrroundtrainer.dto.response.PageResponse;
import com.hrroundtrainer.exception.NotFoundException;
import com.hrroundtrainer.repository.AttemptRepository;
import com.hrroundtrainer.repository.QuestionRepository;
import com.hrroundtrainer.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AttemptServiceTest {

    private static final String QUESTION_TEXT = "Tell me about yourself.";
    private static final String ANSWER = "I am a Java developer with four years of experience in banking software.";
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 2, 3, 4, 5);

    @Mock
    private AttemptRepository attemptRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private QuestionRepository questionRepository;

    @Mock
    private AiFeedbackService aiFeedbackService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private AttemptService attemptService;

    @BeforeEach
    void setUp() {
        attemptService = new AttemptService(attemptRepository, userRepository, questionRepository,
                aiFeedbackService, objectMapper);
    }

    private static User user(long id) {
        User user = new User("ana@example.com", "hash", "Ana");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static Question question(long id) {
        Question question = new Question("Introduction", QUESTION_TEXT);
        ReflectionTestUtils.setField(question, "id", id);
        return question;
    }

    private static Attempt storedAttempt(long id, User user, Question question) {
        Attempt attempt = new Attempt(user, question, ANSWER);
        ReflectionTestUtils.setField(attempt, "id", id);
        attempt.setClarityScore(8);
        attempt.setStructureScore(7);
        attempt.setLengthScore(9);
        attempt.setSuggestions("[\"Tip one\",\"Tip two\"]");
        attempt.setBetterAnswer("Better answer text.");
        attempt.setProvider("mock");
        ReflectionTestUtils.setField(attempt, "createdAt", CREATED_AT);
        return attempt;
    }

    @Test
    void createCallsAiWithTrimmedAnswerAndSavesFeedback() {
        User user = user(7L);
        Question question = question(3L);
        String paddedAnswer = "   " + ANSWER + "   ";
        FeedbackResult feedback = new FeedbackResult(8, 7, 9, List.of("Tip one", "Tip two"), "Better answer text.");

        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(questionRepository.findById(3L)).thenReturn(Optional.of(question));
        when(aiFeedbackService.evaluate(QUESTION_TEXT, ANSWER)).thenReturn(feedback);
        when(aiFeedbackService.providerName()).thenReturn("mock");
        when(attemptRepository.saveAndFlush(any(Attempt.class))).thenAnswer(invocation -> {
            Attempt attempt = invocation.getArgument(0);
            ReflectionTestUtils.setField(attempt, "id", 11L);
            ReflectionTestUtils.setField(attempt, "createdAt", CREATED_AT);
            return attempt;
        });

        AttemptResponse response = attemptService.create(7L, new CreateAttemptRequest(3L, paddedAnswer));

        ArgumentCaptor<Attempt> captor = ArgumentCaptor.forClass(Attempt.class);
        verify(attemptRepository).saveAndFlush(captor.capture());
        Attempt saved = captor.getValue();
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getQuestion()).isSameAs(question);
        assertThat(saved.getAnswerText()).isEqualTo(ANSWER);
        assertThat(saved.getClarityScore()).isEqualTo(8);
        assertThat(saved.getStructureScore()).isEqualTo(7);
        assertThat(saved.getLengthScore()).isEqualTo(9);
        assertThat(saved.getSuggestions()).isEqualTo("[\"Tip one\",\"Tip two\"]");
        assertThat(saved.getBetterAnswer()).isEqualTo("Better answer text.");
        assertThat(saved.getProvider()).isEqualTo("mock");

        assertThat(response.id()).isEqualTo(11L);
        assertThat(response.questionId()).isEqualTo(3L);
        assertThat(response.questionText()).isEqualTo(QUESTION_TEXT);
        assertThat(response.category()).isEqualTo("Introduction");
        assertThat(response.answerText()).isEqualTo(ANSWER);
        assertThat(response.clarityScore()).isEqualTo(8);
        assertThat(response.structureScore()).isEqualTo(7);
        assertThat(response.lengthScore()).isEqualTo(9);
        assertThat(response.averageScore()).isEqualTo(8.0);
        assertThat(response.suggestions()).containsExactly("Tip one", "Tip two");
        assertThat(response.betterAnswer()).isEqualTo("Better answer text.");
        assertThat(response.provider()).isEqualTo("mock");
        assertThat(response.createdAt()).isEqualTo(Instant.parse("2026-01-02T03:04:05Z"));
    }

    @Test
    void createFailsWhenQuestionDoesNotExistAndCallsNoAi() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(7L)));
        when(questionRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attemptService.create(7L, new CreateAttemptRequest(999L, ANSWER)))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Question does not exist.");

        verifyNoInteractions(aiFeedbackService);
        verify(attemptRepository, never()).saveAndFlush(any());
    }

    @Test
    void createFailsWhenUserDoesNotExist() {
        when(userRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attemptService.create(7L, new CreateAttemptRequest(3L, ANSWER)))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("User does not exist.");

        verifyNoInteractions(questionRepository, aiFeedbackService, attemptRepository);
    }

    @Test
    void createSavesNothingWhenAiProviderFails() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(7L)));
        when(questionRepository.findById(3L)).thenReturn(Optional.of(question(3L)));
        AiProviderException failure = new AiProviderException(AiProviderException.PROVIDER_ERROR,
                "The AI provider did not respond after 3 attempt(s). Try again later.");
        when(aiFeedbackService.evaluate(QUESTION_TEXT, ANSWER)).thenThrow(failure);

        assertThatThrownBy(() -> attemptService.create(7L, new CreateAttemptRequest(3L, ANSWER)))
                .isSameAs(failure);

        verify(attemptRepository, never()).saveAndFlush(any());
    }

    @Test
    void createRejectsOutOfRangeScoresFromAnyProviderAndSavesNothing() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(7L)));
        when(questionRepository.findById(3L)).thenReturn(Optional.of(question(3L)));
        when(aiFeedbackService.evaluate(QUESTION_TEXT, ANSWER))
                .thenReturn(new FeedbackResult(11, 5, 5, List.of("Tip"), "Better."));

        assertThatThrownBy(() -> attemptService.create(7L, new CreateAttemptRequest(3L, ANSWER)))
                .isInstanceOf(AiProviderException.class)
                .extracting(e -> ((AiProviderException) e).getCode())
                .isEqualTo(AiProviderException.INVALID_RESPONSE);

        verify(attemptRepository, never()).saveAndFlush(any());
    }

    @Test
    void createRejectsEmptySuggestionsAndSavesNothing() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(7L)));
        when(questionRepository.findById(3L)).thenReturn(Optional.of(question(3L)));
        when(aiFeedbackService.evaluate(QUESTION_TEXT, ANSWER))
                .thenReturn(new FeedbackResult(5, 5, 5, List.of(), "Better."));

        assertThatThrownBy(() -> attemptService.create(7L, new CreateAttemptRequest(3L, ANSWER)))
                .isInstanceOf(AiProviderException.class);

        verify(attemptRepository, never()).saveAndFlush(any());
    }

    @Test
    void listMapsPageAndPassesPageRequest() {
        User user = user(7L);
        Question question = question(3L);
        Attempt first = storedAttempt(12L, user, question);
        Attempt second = storedAttempt(11L, user, question);
        when(attemptRepository.findByUserIdOrderByCreatedAtDescIdDesc(7L, PageRequest.of(1, 2)))
                .thenReturn(new PageImpl<>(List.of(second, first), PageRequest.of(1, 2), 5));

        PageResponse<AttemptSummaryResponse> page = attemptService.list(7L, 1, 2);

        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalElements()).isEqualTo(5);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.last()).isFalse();
        assertThat(page.content()).hasSize(2);
        AttemptSummaryResponse summary = page.content().get(0);
        assertThat(summary.id()).isEqualTo(11L);
        assertThat(summary.questionId()).isEqualTo(3L);
        assertThat(summary.questionText()).isEqualTo(QUESTION_TEXT);
        assertThat(summary.category()).isEqualTo("Introduction");
        assertThat(summary.clarityScore()).isEqualTo(8);
        assertThat(summary.averageScore()).isEqualTo(8.0);
        assertThat(summary.createdAt()).isEqualTo(Instant.parse("2026-01-02T03:04:05Z"));
    }

    @Test
    void getReturnsAttemptOwnedByUser() {
        when(attemptRepository.findByIdAndUserId(11L, 7L))
                .thenReturn(Optional.of(storedAttempt(11L, user(7L), question(3L))));

        AttemptResponse response = attemptService.get(7L, 11L);

        assertThat(response.id()).isEqualTo(11L);
        assertThat(response.suggestions()).containsExactly("Tip one", "Tip two");
        verify(attemptRepository).findByIdAndUserId(11L, 7L);
    }

    @Test
    void getFailsWhenAttemptIsMissingOrOwnedByAnotherUser() {
        when(attemptRepository.findByIdAndUserId(11L, 7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attemptService.get(7L, 11L))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Attempt does not exist.");
    }

    @Test
    void deleteRemovesOwnedAttempt() {
        Attempt attempt = storedAttempt(11L, user(7L), question(3L));
        when(attemptRepository.findByIdAndUserId(11L, 7L)).thenReturn(Optional.of(attempt));

        attemptService.delete(7L, 11L);

        verify(attemptRepository).delete(attempt);
    }

    @Test
    void deleteFailsWhenAttemptIsMissingOrOwnedByAnotherUser() {
        when(attemptRepository.findByIdAndUserId(11L, 7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attemptService.delete(7L, 11L))
                .isInstanceOf(NotFoundException.class);

        verify(attemptRepository, never()).delete(any());
    }
}
