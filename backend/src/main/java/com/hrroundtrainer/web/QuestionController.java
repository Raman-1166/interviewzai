package com.hrroundtrainer.web;

import com.hrroundtrainer.dto.response.CategoryResponse;
import com.hrroundtrainer.dto.response.QuestionResponse;
import com.hrroundtrainer.exception.ErrorResponse;
import com.hrroundtrainer.service.QuestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/questions")
@Validated
@Tag(name = "Questions", description = "HR interview questions grouped by category.")
@SecurityRequirement(name = "jwtCookie")
public class QuestionController {

    private final QuestionService questionService;

    public QuestionController(QuestionService questionService) {
        this.questionService = questionService;
    }

    @GetMapping
    @Operation(summary = "List questions",
            description = "Returns all questions, or only the questions of one category. The category filter ignores case.")
    @ApiResponse(responseCode = "200", description = "Questions, sorted by category then id")
    @ApiResponse(responseCode = "400", description = "Invalid category filter",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "401", description = "Not authenticated")
    public List<QuestionResponse> list(
            @Parameter(description = "Optional category name, for example Introduction", example = "Introduction")
            @RequestParam(required = false)
            @Size(max = 80, message = "Category must be at most 80 characters.")
            String category) {
        return questionService.list(category);
    }

    @GetMapping("/categories")
    @Operation(summary = "List categories", description = "Returns each category name with its number of questions.")
    @ApiResponse(responseCode = "200", description = "Categories, sorted by name")
    @ApiResponse(responseCode = "401", description = "Not authenticated")
    public List<CategoryResponse> categories() {
        return questionService.listCategories();
    }
}
