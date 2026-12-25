package com.hrroundtrainer.web;

import com.hrroundtrainer.dto.response.ProgressResponse;
import com.hrroundtrainer.security.UserPrincipal;
import com.hrroundtrainer.service.ProgressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/progress")
@Tag(name = "Progress", description = "Your score summary and trend.")
@SecurityRequirement(name = "jwtCookie")
public class ProgressController {

    private final ProgressService progressService;

    public ProgressController(ProgressService progressService) {
        this.progressService = progressService;
    }

    @GetMapping
    @Operation(summary = "Get your progress",
            description = "Returns total attempts, average scores, scores per category and the overall score of your "
                    + "last 10 attempts, oldest first. With no attempts, averages are 0 and the lists are empty.")
    @ApiResponse(responseCode = "200", description = "Progress summary")
    @ApiResponse(responseCode = "401", description = "Not authenticated")
    public ProgressResponse progress(@AuthenticationPrincipal UserPrincipal principal) {
        return progressService.getProgress(principal.id());
    }
}
