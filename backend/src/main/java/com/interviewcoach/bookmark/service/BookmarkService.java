package com.interviewcoach.bookmark.service;

import com.interviewcoach.bookmark.domain.Bookmark;
import com.interviewcoach.bookmark.domain.BookmarkType;
import com.interviewcoach.bookmark.dto.BookmarkDtos;
import com.interviewcoach.bookmark.repository.BookmarkRepository;
import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.evaluation.domain.AnswerEvaluation;
import com.interviewcoach.evaluation.repository.AnswerEvaluationRepository;
import com.interviewcoach.interview.domain.InterviewTurn;
import com.interviewcoach.interview.repository.InterviewTurnRepository;
import com.interviewcoach.question.domain.Question;
import com.interviewcoach.question.repository.QuestionRepository;
import com.interviewcoach.training.domain.PracticeAttempt;
import com.interviewcoach.training.repository.PracticeAttemptRepository;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookmarkService {

    private static final int MAX_PAGE_SIZE = 50;

    private final BookmarkRepository bookmarkRepository;
    private final QuestionRepository questionRepository;
    private final InterviewTurnRepository turnRepository;
    private final PracticeAttemptRepository attemptRepository;
    private final AnswerEvaluationRepository evaluationRepository;
    private final BookmarkCacheService cacheService;
    private final Clock clock;

    public BookmarkService(
            BookmarkRepository bookmarkRepository,
            QuestionRepository questionRepository,
            InterviewTurnRepository turnRepository,
            PracticeAttemptRepository attemptRepository,
            AnswerEvaluationRepository evaluationRepository,
            BookmarkCacheService cacheService,
            Clock clock
    ) {
        this.bookmarkRepository = bookmarkRepository;
        this.questionRepository = questionRepository;
        this.turnRepository = turnRepository;
        this.attemptRepository = attemptRepository;
        this.evaluationRepository = evaluationRepository;
        this.cacheService = cacheService;
        this.clock = clock;
    }

    @Transactional
    public BookmarkDtos.BookmarkDto create(UUID userId, BookmarkDtos.CreateBookmarkRequest req) {
        int nonNull = (req.questionId() != null ? 1 : 0)
                + (req.turnId() != null ? 1 : 0)
                + (req.attemptId() != null ? 1 : 0);
        if (nonNull != 1) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    "Specify exactly one of questionId, turnId, or attemptId.");
        }

        String note = req.note() == null || req.note().isBlank() ? null : req.note().trim();
        Bookmark saved;
        String title;
        String subtitle;
        AnswerEvaluation eval = null;

        if (req.questionId() != null) {
            Question q = questionRepository.findByIdAndActiveTrue(req.questionId())
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Question not found."));
            if (bookmarkRepository.existsByUserIdAndQuestionId(userId, q.getId())) {
                throw new ApiException(ErrorCode.CONFLICT, "Question is already bookmarked.");
            }
            saved = bookmarkRepository.save(new Bookmark(UuidV7.generate(), userId, q.getId(), null, null, note, clock.instant()));
            title = q.getQuestionText();
            subtitle = q.getCategory();
        } else if (req.turnId() != null) {
            InterviewTurn turn = turnRepository.findByIdAndUserId(req.turnId(), userId)
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Interview answer not found."));
            if (bookmarkRepository.existsByUserIdAndTurnId(userId, turn.getId())) {
                throw new ApiException(ErrorCode.CONFLICT, "Interview answer is already bookmarked.");
            }
            saved = bookmarkRepository.save(new Bookmark(UuidV7.generate(), userId, null, turn.getId(), null, note, clock.instant()));
            eval = evaluationRepository.findByTurnIdAndUserId(turn.getId(), userId).orElse(null);
            title = turn.getQuestionText();
            subtitle = "Interview turn #" + turn.getSequenceNo();
        } else {
            PracticeAttempt attempt = attemptRepository.findByIdAndUserId(req.attemptId(), userId)
                    .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Practice attempt not found."));
            if (bookmarkRepository.existsByUserIdAndAttemptId(userId, attempt.getId())) {
                throw new ApiException(ErrorCode.CONFLICT, "Practice attempt is already bookmarked.");
            }
            saved = bookmarkRepository.save(new Bookmark(UuidV7.generate(), userId, null, null, attempt.getId(), note, clock.instant()));
            eval = evaluationRepository.findByAttemptIdAndUserId(attempt.getId(), userId).orElse(null);
            title = attempt.getQuestionText();
            subtitle = "Training attempt #" + attempt.getAttemptNumber();
        }

        cacheService.invalidateUser(userId);
        return new BookmarkDtos.BookmarkDto(
                saved.getId(),
                saved.resolveType(),
                firstNonNull(saved.getQuestionId(), saved.getTurnId(), saved.getAttemptId()),
                title,
                subtitle,
                eval == null ? null : eval.getOverallScore(),
                eval != null && eval.isDemoScore(),
                saved.getNote(),
                saved.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public BookmarkDtos.BookmarkKeysDto getKeys(UUID userId) {
        return cacheService.getOrLoadKeys(userId, () -> {
            Map<UUID, UUID> questions = new LinkedHashMap<>();
            Map<UUID, UUID> turns = new LinkedHashMap<>();
            Map<UUID, UUID> attempts = new LinkedHashMap<>();
            for (Bookmark b : bookmarkRepository.findAllByUserId(userId)) {
                if (b.getQuestionId() != null) questions.put(b.getQuestionId(), b.getId());
                else if (b.getTurnId() != null) turns.put(b.getTurnId(), b.getId());
                else if (b.getAttemptId() != null) attempts.put(b.getAttemptId(), b.getId());
            }
            return new BookmarkDtos.BookmarkKeysDto(questions, turns, attempts);
        });
    }

    @Transactional(readOnly = true)
    public PageResponse<BookmarkDtos.BookmarkDto> list(UUID userId, BookmarkType type, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.clamp(size, 1, MAX_PAGE_SIZE));
        Page<Bookmark> paged = type == null
                ? bookmarkRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                : switch (type) {
                    case QUESTION -> bookmarkRepository.findByUserIdAndQuestionIdIsNotNullOrderByCreatedAtDesc(userId, pageable);
                    case TURN -> bookmarkRepository.findByUserIdAndTurnIdIsNotNullOrderByCreatedAtDesc(userId, pageable);
                    case ATTEMPT -> bookmarkRepository.findByUserIdAndAttemptIdIsNotNullOrderByCreatedAtDesc(userId, pageable);
                };

        // Batch-load targets and evaluations in flat queries (zero N+1).
        List<Bookmark> items = paged.getContent();
        List<UUID> qIds = items.stream().map(Bookmark::getQuestionId).filter(java.util.Objects::nonNull).toList();
        List<UUID> tIds = items.stream().map(Bookmark::getTurnId).filter(java.util.Objects::nonNull).toList();
        List<UUID> aIds = items.stream().map(Bookmark::getAttemptId).filter(java.util.Objects::nonNull).toList();

        Map<UUID, Question> qMap = qIds.isEmpty() ? Map.of()
                : questionRepository.findAllById(qIds).stream().collect(Collectors.toMap(Question::getId, Function.identity()));
        Map<UUID, InterviewTurn> tMap = tIds.isEmpty() ? Map.of()
                : turnRepository.findAllById(tIds).stream().filter(t -> t.getUserId().equals(userId))
                        .collect(Collectors.toMap(InterviewTurn::getId, Function.identity()));
        Map<UUID, PracticeAttempt> aMap = aIds.isEmpty() ? Map.of()
                : attemptRepository.findAllById(aIds).stream().filter(a -> a.getUserId().equals(userId))
                        .collect(Collectors.toMap(PracticeAttempt::getId, Function.identity()));
        Map<UUID, AnswerEvaluation> tEvalMap = tIds.isEmpty() ? Map.of()
                : evaluationRepository.findByTurnIdInAndUserId(tIds, userId).stream()
                        .collect(Collectors.toMap(AnswerEvaluation::getTurnId, Function.identity()));
        Map<UUID, AnswerEvaluation> aEvalMap = aIds.isEmpty() ? Map.of()
                : evaluationRepository.findByAttemptIdInAndUserId(aIds, userId).stream()
                        .collect(Collectors.toMap(AnswerEvaluation::getAttemptId, Function.identity()));

        return PageResponse.from(paged.map(b -> {
            if (b.getQuestionId() != null) {
                Question q = qMap.get(b.getQuestionId());
                return new BookmarkDtos.BookmarkDto(b.getId(), BookmarkType.QUESTION, b.getQuestionId(),
                        q == null ? "Question" : q.getQuestionText(), q == null ? "" : q.getCategory(),
                        null, false, b.getNote(), b.getCreatedAt());
            }
            if (b.getTurnId() != null) {
                InterviewTurn t = tMap.get(b.getTurnId());
                AnswerEvaluation e = tEvalMap.get(b.getTurnId());
                return new BookmarkDtos.BookmarkDto(b.getId(), BookmarkType.TURN, b.getTurnId(),
                        t == null ? "Interview answer" : t.getQuestionText(),
                        t == null ? "Interview" : "Interview turn #" + t.getSequenceNo(),
                        e == null ? null : e.getOverallScore(), e != null && e.isDemoScore(),
                        b.getNote(), b.getCreatedAt());
            }
            PracticeAttempt a = aMap.get(b.getAttemptId());
            AnswerEvaluation e = aEvalMap.get(b.getAttemptId());
            return new BookmarkDtos.BookmarkDto(b.getId(), BookmarkType.ATTEMPT, b.getAttemptId(),
                    a == null ? "Practice attempt" : a.getQuestionText(),
                    a == null ? "Training" : "Training attempt #" + a.getAttemptNumber(),
                    e == null ? null : e.getOverallScore(), e != null && e.isDemoScore(),
                    b.getNote(), b.getCreatedAt());
        }));
    }

    @Transactional
    public void delete(UUID userId, UUID bookmarkId) {
        Bookmark b = bookmarkRepository.findByIdAndUserId(bookmarkId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Bookmark not found."));
        bookmarkRepository.delete(b);
        cacheService.invalidateUser(userId);
    }

    private static UUID firstNonNull(UUID a, UUID b, UUID c) {
        return a != null ? a : (b != null ? b : c);
    }
}
