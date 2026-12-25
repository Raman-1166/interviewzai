package com.interviewcoach.queue.service;

import com.interviewcoach.queue.domain.BackgroundJob;
import com.interviewcoach.queue.domain.JobType;

public interface JobHandler {

    JobType jobType();

    void handle(BackgroundJob job);
}
