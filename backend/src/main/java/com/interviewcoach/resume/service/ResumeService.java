package com.interviewcoach.resume.service;

import com.interviewcoach.ai.AiModels;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.queue.domain.BackgroundJob;
import com.interviewcoach.queue.domain.JobType;
import com.interviewcoach.queue.service.JobQueueService;
import com.interviewcoach.resume.domain.Resume;
import com.interviewcoach.resume.domain.ResumeItemSource;
import com.interviewcoach.resume.domain.ResumeProject;
import com.interviewcoach.resume.domain.ResumeSkill;
import com.interviewcoach.resume.dto.ResumeDtos;
import com.interviewcoach.resume.parse.ResumeFileValidator;
import com.interviewcoach.resume.repository.ResumeProjectRepository;
import com.interviewcoach.resume.repository.ResumeRepository;
import com.interviewcoach.resume.repository.ResumeSkillRepository;
import com.interviewcoach.security.EmailVerifiedGuard;
import com.interviewcoach.security.UserPrincipal;
import com.interviewcoach.storage.FileStorageService;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ResumeService {

    private final ResumeRepository resumeRepository;
    private final ResumeSkillRepository skillRepository;
    private final ResumeProjectRepository projectRepository;
    private final ResumeFileValidator fileValidator;
    private final FileStorageService storageService;
    private final JobQueueService jobQueueService;
    private final ResumeCacheService cacheService;
    private final EmailVerifiedGuard emailVerifiedGuard;
    private final Clock clock;

    public ResumeService(
            ResumeRepository resumeRepository,
            ResumeSkillRepository skillRepository,
            ResumeProjectRepository projectRepository,
            ResumeFileValidator fileValidator,
            FileStorageService storageService,
            JobQueueService jobQueueService,
            ResumeCacheService cacheService,
            EmailVerifiedGuard emailVerifiedGuard,
            Clock clock
    ) {
        this.resumeRepository = resumeRepository;
        this.skillRepository = skillRepository;
        this.projectRepository = projectRepository;
        this.fileValidator = fileValidator;
        this.storageService = storageService;
        this.jobQueueService = jobQueueService;
        this.cacheService = cacheService;
        this.emailVerifiedGuard = emailVerifiedGuard;
        this.clock = clock;
    }

    @Transactional
    public ResumeDtos.UploadAcceptedDto upload(UserPrincipal principal, MultipartFile file) {
        // Decision 3: unverified accounts may log in, but cannot upload resumes.
        emailVerifiedGuard.requireVerified(principal);
        if (file == null || file.isEmpty()) {
            throw new ApiException(ErrorCode.INVALID_FILE, "Please attach a PDF or DOCX resume file.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.INVALID_FILE, "Could not read uploaded file.");
        }

        ResumeFileValidator.ValidatedFile validated = fileValidator.validate(file.getOriginalFilename(), bytes);
        UUID resumeId = UuidV7.generate();
        String storageKey = "resumes/" + resumeId + "." + validated.extension();
        storageService.store(storageKey, validated.bytes(), validated.contentType());

        Instant now = clock.instant();
        try {
            resumeRepository.deactivateAllForUser(principal.id(), now);
            Resume resume = new Resume(
                    resumeId,
                    principal.id(),
                    validated.sanitizedFilename(),
                    validated.contentType(),
                    validated.bytes().length,
                    storageKey,
                    validated.sha256(),
                    true,
                    now
            );
            resumeRepository.save(resume);

            BackgroundJob job = jobQueueService.enqueue(
                    principal.id(),
                    JobType.RESUME_PARSE,
                    resumeId,
                    Map.of("resumeId", resumeId.toString())
            );
            cacheService.invalidateUser(principal.id());
            return new ResumeDtos.UploadAcceptedDto(
                    resumeId, job.getId(), resume.getParseStatus(), resume.getOriginalFilename());
        } catch (RuntimeException ex) {
            // Avoid leaking an orphan blob if DB transaction fails.
            try {
                storageService.delete(storageKey);
            } catch (RuntimeException ignored) {
            }
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public List<ResumeDtos.ResumeSummaryDto> list(UUID userId) {
        return resumeRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(ResumeService::toSummaryDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public ResumeDtos.ResumeDetailDto get(UUID userId, UUID resumeId) {
        Resume resume = requireOwned(userId, resumeId);
        return buildDetail(userId, resume);
    }

    @Transactional(readOnly = true)
    public Optional<ResumeDtos.ResumeDetailDto> getActive(UUID userId) {
        return cacheService.getOrLoadActive(userId, () ->
                resumeRepository.findByUserIdAndActiveTrue(userId)
                        .map(resume -> buildDetail(userId, resume)));
    }

    @Transactional(readOnly = true)
    public Optional<AiModels.ResumeContext> getActiveAiContext(UUID userId) {
        return getActive(userId).map(detail -> new AiModels.ResumeContext(
                detail.summary() == null ? "" : detail.summary(),
                detail.experienceYears() == null ? null : detail.experienceYears().doubleValue(),
                detail.skills().stream().map(ResumeDtos.SkillDto::name).toList(),
                detail.projects().stream()
                        .map(p -> new AiModels.ResumeContext.ProjectSnippet(p.title(), p.description(), p.technologies()))
                        .toList()
        ));
    }

    @Transactional
    public ResumeDtos.ResumeDetailDto updateProfile(UUID userId, UUID resumeId, ResumeDtos.UpdateProfileRequest req) {
        Resume resume = requireOwned(userId, resumeId);
        resume.updateProfile(trimToNull(req.summary()), req.experienceYears(), clock.instant());
        resumeRepository.save(resume);
        cacheService.invalidateUser(userId);
        return buildDetail(userId, resume);
    }

    @Transactional
    public ResumeDtos.SkillDto addSkill(UUID userId, UUID resumeId, ResumeDtos.AddSkillRequest req) {
        Resume resume = requireOwned(userId, resumeId);
        String name = req.name().trim();
        if (skillRepository.existsByResumeIdAndNameIgnoreCase(resumeId, name)) {
            throw new ApiException(ErrorCode.CONFLICT, "This skill is already listed on your resume.");
        }
        Instant now = clock.instant();
        ResumeSkill skill = new ResumeSkill(
                UuidV7.generate(), resumeId, userId, name, req.category(), ResumeItemSource.USER_ADDED, now);
        skillRepository.save(skill);
        resume.bumpVersion(now);
        resumeRepository.save(resume);
        cacheService.invalidateUser(userId);
        return toSkillDto(skill);
    }

    @Transactional
    public void deleteSkill(UUID userId, UUID resumeId, UUID skillId) {
        Resume resume = requireOwned(userId, resumeId);
        ResumeSkill skill = skillRepository.findByIdAndResumeIdAndUserId(skillId, resumeId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Skill not found."));
        skillRepository.delete(skill);
        resume.bumpVersion(clock.instant());
        resumeRepository.save(resume);
        cacheService.invalidateUser(userId);
    }

    @Transactional
    public ResumeDtos.ProjectDto addProject(UUID userId, UUID resumeId, ResumeDtos.UpsertProjectRequest req) {
        Resume resume = requireOwned(userId, resumeId);
        List<ResumeProject> existing = projectRepository.findByResumeIdAndUserIdOrderBySortOrderAscCreatedAtAsc(resumeId, userId);
        short nextOrder = (short) Math.min(Short.MAX_VALUE, existing.size());
        Instant now = clock.instant();
        ResumeProject project = new ResumeProject(
                UuidV7.generate(),
                resumeId,
                userId,
                req.title().trim(),
                trimToNull(req.roleTitle()),
                req.description().trim(),
                cleanList(req.technologies()),
                cleanList(req.highlights()),
                ResumeItemSource.USER_ADDED,
                nextOrder,
                now
        );
        projectRepository.save(project);
        resume.bumpVersion(now);
        resumeRepository.save(resume);
        cacheService.invalidateUser(userId);
        return toProjectDto(project);
    }

    @Transactional
    public ResumeDtos.ProjectDto updateProject(UUID userId, UUID resumeId, UUID projectId, ResumeDtos.UpsertProjectRequest req) {
        Resume resume = requireOwned(userId, resumeId);
        ResumeProject project = projectRepository.findByIdAndResumeIdAndUserId(projectId, resumeId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Project not found."));
        Instant now = clock.instant();
        project.update(
                req.title().trim(),
                trimToNull(req.roleTitle()),
                req.description().trim(),
                cleanList(req.technologies()),
                cleanList(req.highlights()),
                now
        );
        projectRepository.save(project);
        resume.bumpVersion(now);
        resumeRepository.save(resume);
        cacheService.invalidateUser(userId);
        return toProjectDto(project);
    }

    @Transactional
    public void deleteProject(UUID userId, UUID resumeId, UUID projectId) {
        Resume resume = requireOwned(userId, resumeId);
        ResumeProject project = projectRepository.findByIdAndResumeIdAndUserId(projectId, resumeId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Project not found."));
        projectRepository.delete(project);
        resume.bumpVersion(clock.instant());
        resumeRepository.save(resume);
        cacheService.invalidateUser(userId);
    }

    @Transactional
    public ResumeDtos.ResumeDetailDto activate(UUID userId, UUID resumeId) {
        Resume resume = requireOwned(userId, resumeId);
        Instant now = clock.instant();
        resumeRepository.deactivateAllForUser(userId, now);
        resume.setActive(true, now);
        resumeRepository.save(resume);
        cacheService.invalidateUser(userId);
        return buildDetail(userId, resume);
    }

    @Transactional
    public void delete(UUID userId, UUID resumeId) {
        Resume resume = requireOwned(userId, resumeId);
        // user_id=NULL so storage cleanup runs reliably even if the user later deletes their account.
        jobQueueService.enqueue(null, JobType.STORAGE_CLEANUP, resumeId, Map.of("storageKey", resume.getStorageKey()));
        resumeRepository.delete(resume);
        cacheService.invalidateUser(userId);
    }

    private Resume requireOwned(UUID userId, UUID resumeId) {
        return resumeRepository.findByIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Resume not found."));
    }

    private ResumeDtos.ResumeDetailDto buildDetail(UUID userId, Resume resume) {
        List<ResumeDtos.SkillDto> skills = skillRepository.findByResumeIdAndUserIdOrderByNameAsc(resume.getId(), userId)
                .stream().map(ResumeService::toSkillDto).toList();
        List<ResumeDtos.ProjectDto> projects = projectRepository
                .findByResumeIdAndUserIdOrderBySortOrderAscCreatedAtAsc(resume.getId(), userId)
                .stream().map(ResumeService::toProjectDto).toList();
        return new ResumeDtos.ResumeDetailDto(
                resume.getId(),
                resume.getOriginalFilename(),
                resume.getContentType(),
                resume.getSizeBytes(),
                resume.getParseStatus(),
                resume.getParseError(),
                resume.getSummary(),
                resume.getExperienceYears(),
                resume.isActive(),
                resume.getVersion(),
                skills,
                projects,
                resume.getParsedAt(),
                resume.getCreatedAt(),
                resume.getUpdatedAt()
        );
    }

    private static ResumeDtos.ResumeSummaryDto toSummaryDto(Resume r) {
        return new ResumeDtos.ResumeSummaryDto(
                r.getId(), r.getOriginalFilename(), r.getContentType(), r.getSizeBytes(),
                r.getParseStatus(), r.getParseError(), r.isActive(), r.getVersion(),
                r.getParsedAt(), r.getCreatedAt(), r.getUpdatedAt()
        );
    }

    private static ResumeDtos.SkillDto toSkillDto(ResumeSkill s) {
        return new ResumeDtos.SkillDto(s.getId(), s.getName(), s.getCategory(), s.getSource());
    }

    private static ResumeDtos.ProjectDto toProjectDto(ResumeProject p) {
        return new ResumeDtos.ProjectDto(
                p.getId(), p.getTitle(), p.getRoleTitle(), p.getDescription(),
                p.getTechnologies(), p.getHighlights(), p.getSource(), p.getSortOrder()
        );
    }

    private static List<String> cleanList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        return values.stream().map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
