package com.hrroundtrainer.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

@Service
public class AttemptService {

    private static final Logger log = LoggerFactory.getLogger(AttemptService.class);
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final AttemptRepository attemptRepository;
    private final UserRepository userRepository;
    private final QuestionRepository questionRepository;
    private final AiFeedbackService aiFeedbackService;
    private final ObjectMapper objectMapper;

    public AttemptService(AttemptRepository attemptRepository,
                          UserRepository userRepository,
                          QuestionRepository questionRepository,
                          AiFeedbackService aiFeedbackService,
                          ObjectMapper objectMapper) {
        this.attemptRepository = attemptRepository;
        this.userRepository = userRepository;
        this.questionRepository = questionRepository;
        this.aiFeedbackService = aiFeedbackService;
        this.objectMapper = objectMapper;
    }

    /**
     * Rates the answer with the AI service and saves the attempt only when the feedback is valid.
     * This method is not transactional on purpose: the external AI call must not hold a database
     * transaction open. Each repository call uses its own short transaction.
     * A provider failure throws AiProviderException and saves nothing.
     */
    public AttemptResponse create(long userId, CreateAttemptRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User does not exist."));
        Question question = questionRepository.findById(request.questionId())
                .orElseThrow(() -> new NotFoundException("Question does not exist."));
        String answer = request.answer().trim();

        long startedAt = System.nanoTime();
        FeedbackResult feedback = aiFeedbackService.evaluate(question.getQuestionText(), answer);
        validateFeedback(feedback);
        long elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000;

        Attempt attempt = new Attempt(user, question, answer);
        attempt.setClarityScore(feedback.clarityScore());
        attempt.setStructureScore(feedback.structureScore());
        attempt.setLengthScore(feedback.lengthScore());
        attempt.setSuggestions(writeSuggestions(feedback.suggestions()));
        attempt.setBetterAnswer(feedback.betterAnswer());
        attempt.setProvider(aiFeedbackService.providerName());

        Attempt saved = attemptRepository.saveAndFlush(attempt);
        log.info("Saved attempt id={} userId={} questionId={} provider={} scores={}/{}/{} aiMillis={}",
                saved.getId(), userId, question.getId(), saved.getProvider(),
                saved.getClarityScore(), saved.getStructureScore(), saved.getLengthScore(), elapsedMillis);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<AttemptSummaryResponse> list(long userId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Attempt> attempts = attemptRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId, pageable);
        List<AttemptSummaryResponse> content = attempts.getContent().stream()
                .map(this::toSummary)
                .toList();
        return new PageResponse<>(content, attempts.getNumber(), attempts.getSize(),
                attempts.getTotalElements(), attempts.getTotalPages(), attempts.isLast());
    }

    @Transactional(readOnly = true)
    public AttemptResponse get(long userId, long attemptId) {
        return attemptRepository.findByIdAndUserId(attemptId, userId)
                .map(this::toResponse)
                .orElseThrow(() -> new NotFoundException("Attempt does not exist."));
    }

    @Transactional
    public void delete(long userId, long attemptId) {
        Attempt attempt = attemptRepository.findByIdAndUserId(attemptId, userId)
                .orElseThrow(() -> new NotFoundException("Attempt does not exist."));
        attemptRepository.delete(attempt);
        log.info("Deleted attempt id={} userId={}", attemptId, userId);
    }

    /**
     * Last check before saving. Keeps bad data out of the database even when a new provider is plugged in.
     */
    private static void validateFeedback(FeedbackResult feedback) {
        if (feedback == null
                || feedback.clarityScore() < 1 || feedback.clarityScore() > 10
                || feedback.structureScore() < 1 || feedback.structureScore() > 10
                || feedback.lengthScore() < 1 || feedback.lengthScore() > 10
                || feedback.suggestions() == null || feedback.suggestions().isEmpty()
                || feedback.betterAnswer() == null || feedback.betterAnswer().isBlank()) {
            throw new AiProviderException(AiProviderException.INVALID_RESPONSE,
                    "The AI provider returned an invalid response. The attempt was not saved. Try again.");
        }
    }

    private String writeSuggestions(List<String> suggestions) {
        try {
            return objectMapper.writeValueAsString(suggestions);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not store suggestions.", e);
        }
    }

    private List<String> readSuggestions(String json) {
        try {
            return objectMapper.readValue(json, STRING_LIST);
        } catch (JsonProcessingException e) {
            log.error("Stored suggestions are not valid JSON", e);
            return List.of();
        }
    }

    private AttemptResponse toResponse(Attempt attempt) {
        Question question = attempt.getQuestion();
        int clarity = attempt.getClarityScore();
        int structure = attempt.getStructureScore();
        int length = attempt.getLengthScore();
        return new AttemptResponse(
                attempt.getId(),
                question.getId(),
                question.getQuestionText(),
                question.getCategory(),
                attempt.getAnswerText(),
                clarity,
                structure,
                length,
                Scores.average(clarity, structure, length),
                readSuggestions(attempt.getSuggestions()),
                attempt.getBetterAnswer(),
                attempt.getProvider(),
                toInstant(attempt));
    }

    private AttemptSummaryResponse toSummary(Attempt attempt) {
        Question question = attempt.getQuestion();
        int clarity = attempt.getClarityScore();
        int structure = attempt.getStructureScore();
        int length = attempt.getLengthScore();
        return new AttemptSummaryResponse(
                attempt.getId(),
                question.getId(),
                question.getQuestionText(),
                question.getCategory(),
                clarity,
                structure,
                length,
                Scores.average(clarity, structure, length),
                toInstant(attempt));
    }

    private static Instant toInstant(Attempt attempt) {
        return attempt.getCreatedAt() == null ? null : attempt.getCreatedAt().toInstant(ZoneOffset.UTC);
    }
}
