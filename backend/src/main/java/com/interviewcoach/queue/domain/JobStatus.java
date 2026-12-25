package com.interviewcoach.queue.domain;

public enum JobStatus {
    PENDING,
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED,
    DEAD_LETTER
}
