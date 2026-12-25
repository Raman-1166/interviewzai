package com.interviewcoach.resume.web;

import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.resume.dto.ResumeDtos;
import com.interviewcoach.resume.service.ResumeService;
import com.interviewcoach.security.UserPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/resumes")
public class ResumeController {

    private final ResumeService resumeService;

    public ResumeController(ResumeService resumeService) {
        this.resumeService = resumeService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResumeDtos.UploadAcceptedDto> upload(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestPart("file") MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(resumeService.upload(principal, file));
    }

    @GetMapping
    public ResponseEntity<List<ResumeDtos.ResumeSummaryDto>> list(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(resumeService.list(principal.id()));
    }

    @GetMapping("/active")
    public ResponseEntity<ResumeDtos.ResumeDetailDto> getActive(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(resumeService.getActive(principal.id())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "No active resume found.")));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResumeDtos.ResumeDetailDto> get(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(resumeService.get(principal.id(), id));
    }

    @PutMapping("/{id}/profile")
    public ResponseEntity<ResumeDtos.ResumeDetailDto> updateProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody ResumeDtos.UpdateProfileRequest request
    ) {
        return ResponseEntity.ok(resumeService.updateProfile(principal.id(), id, request));
    }

    @PostMapping("/{id}/skills")
    public ResponseEntity<ResumeDtos.SkillDto> addSkill(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody ResumeDtos.AddSkillRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(resumeService.addSkill(principal.id(), id, request));
    }

    @DeleteMapping("/{id}/skills/{skillId}")
    public ResponseEntity<Void> deleteSkill(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @PathVariable UUID skillId
    ) {
        resumeService.deleteSkill(principal.id(), id, skillId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/projects")
    public ResponseEntity<ResumeDtos.ProjectDto> addProject(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody ResumeDtos.UpsertProjectRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(resumeService.addProject(principal.id(), id, request));
    }

    @PutMapping("/{id}/projects/{projectId}")
    public ResponseEntity<ResumeDtos.ProjectDto> updateProject(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @PathVariable UUID projectId,
            @Valid @RequestBody ResumeDtos.UpsertProjectRequest request
    ) {
        return ResponseEntity.ok(resumeService.updateProject(principal.id(), id, projectId, request));
    }

    @DeleteMapping("/{id}/projects/{projectId}")
    public ResponseEntity<Void> deleteProject(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @PathVariable UUID projectId
    ) {
        resumeService.deleteProject(principal.id(), id, projectId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/activate")
    public ResponseEntity<ResumeDtos.ResumeDetailDto> activate(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(resumeService.activate(principal.id(), id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        resumeService.delete(principal.id(), id);
        return ResponseEntity.noContent().build();
    }
}
