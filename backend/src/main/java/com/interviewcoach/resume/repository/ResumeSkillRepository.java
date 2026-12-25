package com.interviewcoach.resume.repository;

import com.interviewcoach.resume.domain.ResumeItemSource;
import com.interviewcoach.resume.domain.ResumeSkill;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ResumeSkillRepository extends JpaRepository<ResumeSkill, UUID> {

    List<ResumeSkill> findByResumeIdAndUserIdOrderByNameAsc(UUID resumeId, UUID userId);

    Optional<ResumeSkill> findByIdAndResumeIdAndUserId(UUID id, UUID resumeId, UUID userId);

    @Query("SELECT COUNT(s) > 0 FROM ResumeSkill s WHERE s.resumeId = :resumeId AND LOWER(s.name) = LOWER(:name)")
    boolean existsByResumeIdAndNameIgnoreCase(@Param("resumeId") UUID resumeId, @Param("name") String name);

    void deleteByResumeIdAndSource(UUID resumeId, ResumeItemSource source);
}
