package com.interviewcoach.resume.service;

import com.interviewcoach.ai.AiModels;
import com.interviewcoach.ai.AiProvider;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.queue.domain.BackgroundJob;
import com.interviewcoach.queue.domain.JobType;
import com.interviewcoach.queue.service.JobHandler;
import com.interviewcoach.resume.domain.Resume;
import com.interviewcoach.resume.domain.ResumeItemSource;
import com.interviewcoach.resume.domain.ResumeProject;
import com.interviewcoach.resume.domain.ResumeSkill;
import com.interviewcoach.resume.domain.SkillCategory;
import com.interviewcoach.resume.parse.ResumeTextExtractor;
import com.interviewcoach.resume.repository.ResumeProjectRepository;
import com.interviewcoach.resume.repository.ResumeRepository;
import com.interviewcoach.resume.repository.ResumeSkillRepository;
import com.interviewcoach.storage.FileStorageService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ResumeParseJobHandler implements JobHandler {

    private static final Logger log = LoggerFactory.getLogger(ResumeParseJobHandler.class);

    private final ResumeRepository resumeRepository;
    private final ResumeSkillRepository skillRepository;
    private final ResumeProjectRepository projectRepository;
    private final FileStorageService storageService;
    private final ResumeTextExtractor textExtractor;
    private final AiProvider aiProvider;
    private final ResumeCacheService cacheService;
    private final Clock clock;

    public ResumeParseJobHandler(
            ResumeRepository resumeRepository,
            ResumeSkillRepository skillRepository,
            ResumeProjectRepository projectRepository,
            FileStorageService storageService,
            ResumeTextExtractor textExtractor,
            AiProvider aiProvider,
            ResumeCacheService cacheService,
            Clock clock
    ) {
        this.resumeRepository = resumeRepository;
        this.skillRepository = skillRepository;
        this.projectRepository = projectRepository;
        this.storageService = storageService;
        this.textExtractor = textExtractor;
        this.aiProvider = aiProvider;
        this.cacheService = cacheService;
        this.clock = clock;
    }

    @Override
    public JobType jobType() {
        return JobType.RESUME_PARSE;
    }

    @Override
    @Transactional
    public void handle(BackgroundJob job) {
        UUID resumeId = job.getResourceId();
        UUID userId = job.getUserId();
        if (resumeId == null || userId == null) {
            return;
        }
        Optional<Resume> resumeOpt = resumeRepository.findByIdAndUserId(resumeId, userId);
        if (resumeOpt.isEmpty()) {
            // Resume was deleted before the worker picked up the job.
            return;
        }
        Resume resume = resumeOpt.get();
        Instant now = clock.instant();
        resume.markProcessing(now);
        resumeRepository.save(resume);

        String rawText;
        try {
            byte[] fileBytes = storageService.load(resume.getStorageKey());
            rawText = textExtractor.extract(fileBytes, resume.getContentType());
        } catch (ApiException ex) {
            resume.markParseFailed(ex.getMessage(), clock.instant());
            resumeRepository.save(resume);
            cacheService.invalidateUser(userId);
            log.warn("resume_parse_failed_terminal resumeId={} code={}", resumeId, ex.getCode());
            return;
        }

        AiModels.ResumeProfileDraft draft;
        try {
            draft = aiProvider.extractResumeProfile(rawText);
        } catch (ApiException ex) {
            if (ex.getCode() == ErrorCode.AI_INVALID_RESPONSE) {
                resume.markParseFailed(ex.getMessage(), clock.instant());
                resumeRepository.save(resume);
                cacheService.invalidateUser(userId);
                return;
            }
            // Retry transient AI provider failures via JobWorkerProcessor backoff.
            throw ex;
        }

        Instant done = clock.instant();
        skillRepository.deleteByResumeIdAndSource(resumeId, ResumeItemSource.EXTRACTED);
        projectRepository.deleteByResumeIdAndSource(resumeId, ResumeItemSource.EXTRACTED);

        // Preserve USER_ADDED skills and avoid duplicate name conflicts.
        Set<String> existingSkillNames = new HashSet<>();
        for (ResumeSkill kept : skillRepository.findByResumeIdAndUserIdOrderByNameAsc(resumeId, userId)) {
            existingSkillNames.add(kept.getName().toLowerCase(Locale.ROOT));
        }
        for (AiModels.ExtractedSkill extracted : draft.skills()) {
            String name = extracted.name() == null ? "" : extracted.name().trim();
            if (!name.isEmpty() && name.length() <= 80 && existingSkillNames.add(name.toLowerCase(Locale.ROOT))) {
                skillRepository.save(new ResumeSkill(
                        UuidV7.generate(),
                        resumeId,
                        userId,
                        name,
                        SkillCategory.fromStringOrOther(extracted.category()),
                        ResumeItemSource.EXTRACTED,
                        done
                ));
            }
        }

        short order = 0;
        for (AiModels.ExtractedProject p : draft.projects()) {
            if (p.title() == null || p.title().isBlank() || p.description() == null || p.description().isBlank()) {
                continue;
            }
            projectRepository.save(new ResumeProject(
                    UuidV7.generate(),
                    resumeId,
                    userId,
                    truncate(p.title().trim(), 150),
                    p.roleTitle() == null ? null : truncate(p.roleTitle().trim(), 100),
                    p.description().trim(),
                    p.technologies() == null ? List.of() : p.technologies(),
                    p.highlights() == null ? List.of() : p.highlights(),
                    ResumeItemSource.EXTRACTED,
                    order++,
                    done
            ));
        }

        BigDecimal expYears = draft.experienceYears() == null
                ? null
                : BigDecimal.valueOf(Math.max(0.0, Math.min(60.0, draft.experienceYears())))
                        .setScale(1, RoundingMode.HALF_UP);
        resume.markParsed(rawText, draft.summary(), expYears, done);
        resumeRepository.save(resume);
        cacheService.invalidateUser(userId);
        log.info("resume_parse_completed resumeId={} skillCount={} projectCount={}",
                resumeId, draft.skills().size(), draft.projects().size());
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
