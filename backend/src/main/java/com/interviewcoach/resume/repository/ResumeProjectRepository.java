package com.interviewcoach.resume.repository;

import com.interviewcoach.resume.domain.ResumeItemSource;
import com.interviewcoach.resume.domain.ResumeProject;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResumeProjectRepository extends JpaRepository<ResumeProject, UUID> {

    List<ResumeProject> findByResumeIdAndUserIdOrderBySortOrderAscCreatedAtAsc(UUID resumeId, UUID userId);

    Optional<ResumeProject> findByIdAndResumeIdAndUserId(UUID id, UUID resumeId, UUID userId);

    void deleteByResumeIdAndSource(UUID resumeId, ResumeItemSource source);
}
