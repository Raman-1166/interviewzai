package com.hrroundtrainer.dto.response;

import java.time.Instant;

public record TrendPoint(long attemptId, Instant createdAt, double overallScore) {
}
