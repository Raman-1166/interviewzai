package com.interviewcoach.question;

import static org.assertj.core.api.Assertions.assertThat;

import com.interviewcoach.admin.service.AdminQuestionService;
import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.question.domain.QuestionDifficulty;
import com.interviewcoach.question.dto.QuestionDtos;
import com.interviewcoach.question.service.QuestionService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class QuestionPostgresIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private QuestionService questionService;
    @Autowired
    private AdminQuestionService adminService;

    @Test
    void seededSearchCategoriesAndAdminCrudWorkAgainstPostgres() {
        List<QuestionDtos.CategoryCountDto> categories = questionService.listCategories();
        assertThat(categories.stream().mapToLong(QuestionDtos.CategoryCountDto::count).sum()).isEqualTo(35L);

        PageResponse<QuestionDtos.QuestionDto> search = questionService.listActiveQuestions(
                "disagreed", null, null, 0, 10);
        assertThat(search.items()).hasSize(1);

        UUID actor = null;
        QuestionDtos.AdminQuestionDto created = adminService.create(actor, new QuestionDtos.UpsertQuestionRequest(
                "Leadership & Ownership", QuestionDifficulty.HARD,
                "Describe a time you mentored someone through a tough launch.",
                "Highlight coaching habits and results.",
                List.of("mentorship", "launch")
        ));
        adminService.setStatus(actor, created.id(), false);
        assertThat(adminService.listAll("mentored", null, null, false, 0, 10).items()).hasSize(1);
        assertThat(questionService.listActiveQuestions("mentored", null, null, 0, 10).items()).isEmpty();
        assertThat(adminService.listAuditLogs(0, 10).totalItems()).isGreaterThanOrEqualTo(2);
    }
}
