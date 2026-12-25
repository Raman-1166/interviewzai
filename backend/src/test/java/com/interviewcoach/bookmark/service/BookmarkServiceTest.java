package com.interviewcoach.bookmark.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.interviewcoach.bookmark.domain.Bookmark;
import com.interviewcoach.bookmark.domain.BookmarkType;
import com.interviewcoach.bookmark.dto.BookmarkDtos;
import com.interviewcoach.bookmark.repository.BookmarkRepository;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.evaluation.repository.AnswerEvaluationRepository;
import com.interviewcoach.interview.repository.InterviewTurnRepository;
import com.interviewcoach.question.domain.Question;
import com.interviewcoach.question.domain.QuestionDifficulty;
import com.interviewcoach.question.repository.QuestionRepository;
import com.interviewcoach.training.repository.PracticeAttemptRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class BookmarkServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    @SuppressWarnings("unchecked")
    @Test
    void enforcesSingleTargetOwnershipDuplicatesAndCacheInvalidation() {
        BookmarkRepository bookmarkRepo = mock(BookmarkRepository.class);
        QuestionRepository questionRepo = mock(QuestionRepository.class);
        InterviewTurnRepository turnRepo = mock(InterviewTurnRepository.class);
        PracticeAttemptRepository attemptRepo = mock(PracticeAttemptRepository.class);
        AnswerEvaluationRepository evalRepo = mock(AnswerEvaluationRepository.class);
        BookmarkCacheService cache = mock(BookmarkCacheService.class);
        when(cache.getOrLoadKeys(any(), any(Supplier.class)))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());

        BookmarkService service = new BookmarkService(
                bookmarkRepo, questionRepo, turnRepo, attemptRepo, evalRepo, cache, Clock.fixed(NOW, ZoneOffset.UTC));

        UUID userId = UuidV7.generate();
        UUID qId = UuidV7.generate();
        UUID tId = UuidV7.generate();

        // 0 targets or 2 targets rejected
        assertThatThrownBy(() -> service.create(userId, new BookmarkDtos.CreateBookmarkRequest(null, null, null, null)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.VALIDATION_ERROR);
        assertThatThrownBy(() -> service.create(userId, new BookmarkDtos.CreateBookmarkRequest(qId, tId, null, null)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.VALIDATION_ERROR);

        // Ownership 404 when turn belongs to another user
        when(turnRepo.findByIdAndUserId(tId, userId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(userId, new BookmarkDtos.CreateBookmarkRequest(null, tId, null, null)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.NOT_FOUND);

        // Valid question bookmark
        Question q = new Question(qId, "Intro", QuestionDifficulty.EASY, "Tell me about yourself.", null, List.of(), null, NOW);
        when(questionRepo.findByIdAndActiveTrue(qId)).thenReturn(Optional.of(q));
        when(bookmarkRepo.existsByUserIdAndQuestionId(userId, qId)).thenReturn(false);
        when(bookmarkRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        BookmarkDtos.BookmarkDto created = service.create(userId, new BookmarkDtos.CreateBookmarkRequest(qId, null, null, "  revisit  "));
        assertThat(created.type()).isEqualTo(BookmarkType.QUESTION);
        assertThat(created.note()).isEqualTo("revisit");

        // Duplicate rejected
        when(bookmarkRepo.existsByUserIdAndQuestionId(userId, qId)).thenReturn(true);
        assertThatThrownBy(() -> service.create(userId, new BookmarkDtos.CreateBookmarkRequest(qId, null, null, null)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo(ErrorCode.CONFLICT);

        // Keys map returned
        Bookmark saved = new Bookmark(created.id(), userId, qId, null, null, "revisit", NOW);
        when(bookmarkRepo.findAllByUserId(userId)).thenReturn(List.of(saved));
        assertThat(service.getKeys(userId).questions()).containsEntry(qId, created.id());

        // Delete invalidates cache
        when(bookmarkRepo.findByIdAndUserId(created.id(), userId)).thenReturn(Optional.of(saved));
        service.delete(userId, created.id());
        verify(bookmarkRepo).delete(saved);
        verify(cache, times(2)).invalidateUser(userId);
    }
}
