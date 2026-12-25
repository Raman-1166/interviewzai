package com.hrroundtrainer.dto.response;

import java.util.List;

/**
 * Stable page shape for list endpoints. The internal page class is never sent to clients.
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last
) {
}
