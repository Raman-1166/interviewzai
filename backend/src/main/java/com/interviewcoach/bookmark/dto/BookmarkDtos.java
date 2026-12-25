package com.interviewcoach.bookmark.dto;

import com.interviewcoach.bookmark.domain.BookmarkType;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class BookmarkDtos {

    private BookmarkDtos() {
    }

    public record CreateBookmarkRequest(
            UUID questionId,
            UUID turnId,
            UUID attemptId,
            @Size(max = 400) String note
    ) {
    }

    public record BookmarkDto(
            UUID id,
            BookmarkType type,
            UUID targetId,
            String title,
            String subtitle,
            BigDecimal overallScore,
            boolean isDemoScore,
            String note,
            Instant createdAt
    ) {
    }

    public record BookmarkKeysDto(
            Map<UUID, UUID> questions,
            Map<UUID, UUID> turns,
            Map<UUID, UUID> attempts
    ) {
    }
}
