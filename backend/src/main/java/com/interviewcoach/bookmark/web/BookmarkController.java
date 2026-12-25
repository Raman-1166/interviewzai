package com.interviewcoach.bookmark.web;

import com.interviewcoach.bookmark.domain.BookmarkType;
import com.interviewcoach.bookmark.dto.BookmarkDtos;
import com.interviewcoach.bookmark.service.BookmarkService;
import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.security.UserPrincipal;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bookmarks")
public class BookmarkController {

    private final BookmarkService bookmarkService;

    public BookmarkController(BookmarkService bookmarkService) {
        this.bookmarkService = bookmarkService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<BookmarkDtos.BookmarkDto>> list(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) BookmarkType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(bookmarkService.list(principal.id(), type, page, size));
    }

    @GetMapping("/keys")
    public ResponseEntity<BookmarkDtos.BookmarkKeysDto> keys(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(bookmarkService.getKeys(principal.id()));
    }

    @PostMapping
    public ResponseEntity<BookmarkDtos.BookmarkDto> create(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody BookmarkDtos.CreateBookmarkRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookmarkService.create(principal.id(), request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        bookmarkService.delete(principal.id(), id);
        return ResponseEntity.noContent().build();
    }
}
