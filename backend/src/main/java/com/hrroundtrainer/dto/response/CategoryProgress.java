package com.hrroundtrainer.dto.response;

public record CategoryProgress(
        String category,
        long attempts,
        double clarity,
        double structure,
        double length,
        double overall
) {
}
