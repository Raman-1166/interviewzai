package com.interviewcoach.resume.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.interviewcoach.ai.MockAiProvider;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.queue.domain.BackgroundJob;
import com.interviewcoach.queue.domain.JobType;
import com.interviewcoach.resume.domain.Resume;
import com.interviewcoach.resume.domain.ResumeItemSource;
import com.interviewcoach.resume.domain.ResumeParseStatus;
import com.interviewcoach.resume.domain.ResumeSkill;
import com.interviewcoach.resume.domain.SkillCategory;
import com.interviewcoach.resume.parse.ResumeTextExtractor;
import com.interviewcoach.resume.repository.ResumeProjectRepository;
import com.interviewcoach.resume.repository.ResumeRepository;
import com.interviewcoach.resume.repository.ResumeSkillRepository;
import com.interviewcoach.storage.LocalDiskStorageService;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ResumeParseJobHandlerTest {

    @TempDir
    Path tempDir;

    @Test
    void parsesPdfPreservesUserAddedSkillsAndInvalidatesCache() throws Exception {
        Instant now = Instant.parse("2026-12-25T10:00:00Z");
        ResumeRepository resumeRepo = mock(ResumeRepository.class);
        ResumeSkillRepository skillRepo = mock(ResumeSkillRepository.class);
        ResumeProjectRepository projectRepo = mock(ResumeProjectRepository.class);
        ResumeCacheService cacheService = mock(ResumeCacheService.class);
        LocalDiskStorageService storage = new LocalDiskStorageService(tempDir);

        UUID userId = UuidV7.generate();
        UUID resumeId = UuidV7.generate();
        String key = "resumes/" + resumeId + ".pdf";
        byte[] pdfBytes = createPdfBytes("3 years Java Spring Boot PostgreSQL Redis Docker");
        storage.store(key, pdfBytes, "application/pdf");

        Resume resume = new Resume(resumeId, userId, "cv.pdf", "application/pdf",
                pdfBytes.length, key, "a".repeat(64), true, now);
        when(resumeRepo.findByIdAndUserId(resumeId, userId)).thenReturn(Optional.of(resume));

        // Pretend user already added "Java" manually -> handler must not insert a duplicate!
        when(skillRepo.findByResumeIdAndUserIdOrderByNameAsc(resumeId, userId)).thenReturn(List.of(
                new ResumeSkill(UuidV7.generate(), resumeId, userId, "Java", SkillCategory.LANGUAGE, ResumeItemSource.USER_ADDED, now)));

        ResumeParseJobHandler handler = new ResumeParseJobHandler(
                resumeRepo, skillRepo, projectRepo, storage, new ResumeTextExtractor(),
                new MockAiProvider(), cacheService, Clock.fixed(now, ZoneOffset.UTC));

        BackgroundJob job = new BackgroundJob(UuidV7.generate(), userId, JobType.RESUME_PARSE, resumeId, Map.of(), (short) 3, now);
        handler.handle(job);

        assertThat(resume.getParseStatus()).isEqualTo(ResumeParseStatus.COMPLETED);
        assertThat(resume.getExperienceYears().doubleValue()).isEqualTo(3.0);
        verify(skillRepo).deleteByResumeIdAndSource(resumeId, ResumeItemSource.EXTRACTED);
        // 4 newly inserted (Spring Boot, PostgreSQL, Redis, Docker) — Java skipped because USER_ADDED
        verify(skillRepo, times(4)).save(any(ResumeSkill.class));
        verify(cacheService).invalidateUser(userId);
    }

    @Test
    void marksFailedWithoutThrowingOnUnreadablePdf() {
        Instant now = Instant.parse("2026-12-25T10:00:00Z");
        ResumeRepository resumeRepo = mock(ResumeRepository.class);
        ResumeCacheService cacheService = mock(ResumeCacheService.class);
        LocalDiskStorageService storage = new LocalDiskStorageService(tempDir);

        UUID userId = UuidV7.generate();
        UUID resumeId = UuidV7.generate();
        String key = "resumes/" + resumeId + ".pdf";
        storage.store(key, new byte[]{1, 2, 3}, "application/pdf");

        Resume resume = new Resume(resumeId, userId, "corrupt.pdf", "application/pdf",
                3, key, "b".repeat(64), true, now);
        when(resumeRepo.findByIdAndUserId(resumeId, userId)).thenReturn(Optional.of(resume));

        ResumeParseJobHandler handler = new ResumeParseJobHandler(
                resumeRepo, mock(ResumeSkillRepository.class), mock(ResumeProjectRepository.class),
                storage, new ResumeTextExtractor(), new MockAiProvider(), cacheService, Clock.fixed(now, ZoneOffset.UTC));

        BackgroundJob job = new BackgroundJob(UuidV7.generate(), userId, JobType.RESUME_PARSE, resumeId, Map.of(), (short) 3, now);
        handler.handle(job);

        assertThat(resume.getParseStatus()).isEqualTo(ResumeParseStatus.FAILED);
        assertThat(resume.getParseError()).isNotBlank();
        verify(cacheService).invalidateUser(userId);
    }

    private static byte[] createPdfBytes(String text) throws Exception {
        try (var doc = new org.apache.pdfbox.pdmodel.PDDocument();
             var out = new java.io.ByteArrayOutputStream()) {
            var page = new org.apache.pdfbox.pdmodel.PDPage();
            doc.addPage(page);
            try (var cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(
                        org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText(text);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
