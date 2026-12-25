package com.interviewcoach.question.web;

import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.question.domain.QuestionDifficulty;
import com.interviewcoach.question.dto.QuestionDtos;
import com.interviewcoach.question.service.QuestionService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/questions")
public class QuestionController {

    private final QuestionService questionService;

    public QuestionController(QuestionService questionService) {
        this.questionService = questionService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<QuestionDtos.QuestionDto>> listQuestions(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) QuestionDifficulty difficulty,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(questionService.listActiveQuestions(q, category, difficulty, page, size));
    }

    @GetMapping("/categories")
    public ResponseEntity<List<QuestionDtos.CategoryCountDto>> categories() {
        return ResponseEntity.ok(questionService.listCategories());
    }

    @GetMapping("/{id}")
    public ResponseEntity<QuestionDtos.QuestionDto> getQuestion(@PathVariable UUID id) {
        return ResponseEntity.ok(questionService.getActiveQuestion(id));
    }
}
