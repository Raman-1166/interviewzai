package com.hrroundtrainer.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrroundtrainer.domain.Question;
import com.hrroundtrainer.ratelimit.RateLimiter;
import com.hrroundtrainer.repository.AttemptRepository;
import com.hrroundtrainer.repository.QuestionRepository;
import com.hrroundtrainer.repository.UserRepository;
import com.hrroundtrainer.security.JwtCookieFilter;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AttemptControllerIntegrationTest {

    private static final String PASSWORD = "S3curePassw0rd!";
    private static final String XSRF_HEADER = "X-XSRF-TOKEN";
    private static final String ANSWER_ONE = "I learned to test my code early. I joined a small team and we wrote a web shop in three months. "
            + "We added unit tests for the most important parts because errors cost us time.";
    private static final String ANSWER_TWO = "I studied computer science and I built a small library app for my team. "
            + "First I listed the features, then I built them one by one. As a result the team used it every day.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AttemptRepository attemptRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private RateLimiter rateLimiter;

    private long introductionQuestionId;

    /**
     * The cookies and CSRF token of one signed-in user. Write requests must echo the token in X-XSRF-TOKEN.
     */
    private record Session(Cookie jwt, Cookie xsrf, String xsrfToken) {
    }

    @BeforeEach
    void resetState() {
        attemptRepository.deleteAll();
        userRepository.deleteAll();
        rateLimiter.reset();
        List<Question> introduction = questionRepository.findByCategoryIgnoreCaseOrderByIdAsc("Introduction");
        introductionQuestionId = introduction.get(0).getId(); // "Tell me about yourself."
    }

    // ---------- helpers ----------

    private static String cookieValue(MvcResult result, String name) {
        for (String setCookie : result.getResponse().getHeaders(HttpHeaders.SET_COOKIE)) {
            String pair = setCookie.split(";", 2)[0];
            int separator = pair.indexOf('=');
            if (separator > 0 && pair.substring(0, separator).trim().equals(name)) {
                return pair.substring(separator + 1).trim();
            }
        }
        return null;
    }

    private Session signedIn(String email) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "email", email,
                "password", PASSWORD,
                "displayName", "Ana"));
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        String jwt = cookieValue(result, JwtCookieFilter.COOKIE_NAME);
        String xsrf = cookieValue(result, "XSRF-TOKEN");
        assertThat(jwt).isNotBlank();
        assertThat(xsrf).isNotBlank();
        return new Session(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt), new Cookie("XSRF-TOKEN", xsrf), xsrf);
    }

    private String createAttemptBody(long questionId, String answer) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("questionId", questionId);
        body.put("answer", answer);
        return objectMapper.writeValueAsString(body);
    }

    private ResultActions postAttempt(Session session, long questionId, String answer) throws Exception {
        return mockMvc.perform(post("/api/attempts")
                .cookie(session.jwt(), session.xsrf())
                .header(XSRF_HEADER, session.xsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(createAttemptBody(questionId, answer)));
    }

    private ResultActions postRawBody(Session session, String json) throws Exception {
        return mockMvc.perform(post("/api/attempts")
                .cookie(session.jwt(), session.xsrf())
                .header(XSRF_HEADER, session.xsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions deleteAttempt(Session session, String id) throws Exception {
        return mockMvc.perform(delete("/api/attempts/" + id)
                .cookie(session.jwt(), session.xsrf())
                .header(XSRF_HEADER, session.xsrfToken()));
    }

    private ResultActions getAttempts(Session session, String... params) throws Exception {
        var request = get("/api/attempts").cookie(session.jwt());
        for (int i = 0; i + 1 < params.length; i += 2) {
            request = request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private long createAndGetId(Session session, String answer) throws Exception {
        MvcResult result = postAttempt(session, introductionQuestionId, answer)
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("id").asLong();
    }

    // ---------- create ----------

    @Test
    void createRequiresAuthentication() throws Exception {
        MvcResult csrf = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        String token = cookieValue(csrf, "XSRF-TOKEN");

        mockMvc.perform(post("/api/attempts")
                        .cookie(new Cookie("XSRF-TOKEN", token))
                        .header(XSRF_HEADER, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createAttemptBody(introductionQuestionId, ANSWER_ONE)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void createWithoutCsrfHeaderReturns403AndSavesNothing() throws Exception {
        Session session = signedIn("ana@example.com");

        mockMvc.perform(post("/api/attempts")
                        .cookie(session.jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createAttemptBody(introductionQuestionId, ANSWER_ONE)))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/attempts/1").cookie(session.jwt()))
                .andExpect(status().isForbidden());

        assertThat(attemptRepository.count()).isZero();
    }

    @Test
    void createRejectsShortAnswerMissingQuestionIdAndTooLongAnswer() throws Exception {
        Session session = signedIn("ana@example.com");

        postAttempt(session, introductionQuestionId, "too short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.answer").isNotEmpty());

        postRawBody(session, "{\"answer\":\"" + ANSWER_ONE + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.questionId").isNotEmpty());

        postAttempt(session, introductionQuestionId, "a".repeat(5001))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.answer").isNotEmpty());

        postAttempt(session, -5L, ANSWER_ONE)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.questionId").isNotEmpty());

        assertThat(attemptRepository.count()).isZero();
    }

    @Test
    void createRejectsUnknownQuestionWith404AndSavesNothing() throws Exception {
        Session session = signedIn("ana@example.com");

        postAttempt(session, 999_999L, ANSWER_ONE)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Question does not exist."));

        assertThat(attemptRepository.count()).isZero();
    }

    @Test
    void createReturnsFeedbackAndSavesAttemptForTheUser() throws Exception {
        Session session = signedIn("ana@example.com");

        MvcResult result = postAttempt(session, introductionQuestionId, "  " + ANSWER_ONE + "  ")
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.path("id").asLong()).isPositive();
        assertThat(body.path("questionId").asLong()).isEqualTo(introductionQuestionId);
        assertThat(body.path("questionText").asText()).isEqualTo("Tell me about yourself.");
        assertThat(body.path("category").asText()).isEqualTo("Introduction");
        assertThat(body.path("answerText").asText()).isEqualTo(ANSWER_ONE);
        assertThat(body.path("clarityScore").asInt()).isBetween(1, 10);
        assertThat(body.path("structureScore").asInt()).isBetween(1, 10);
        assertThat(body.path("lengthScore").asInt()).isBetween(1, 10);
        assertThat(body.path("averageScore").asDouble()).isBetween(1.0, 10.0);
        assertThat(body.path("suggestions").isArray()).isTrue();
        assertThat(body.path("suggestions").size()).isBetween(1, 5);
        assertThat(body.path("betterAnswer").asText()).isNotBlank();
        assertThat(body.path("provider").asText()).isEqualTo("mock");
        assertThat(body.path("createdAt").asText()).isNotBlank();

        assertThat(attemptRepository.count()).isEqualTo(1);
        var stored = attemptRepository.findAll().get(0);
        // Lazy relations are read outside a transaction here, so compare ids only.
        assertThat(stored.getUser().getId())
                .isEqualTo(userRepository.findByEmail("ana@example.com").orElseThrow().getId());
        assertThat(stored.getAnswerText()).isEqualTo(ANSWER_ONE);
        assertThat(stored.getQuestion().getId()).isEqualTo(introductionQuestionId);

        // The stored attempt is returned again by GET /api/attempts/{id}.
        long id = body.path("id").asLong();
        mockMvc.perform(get("/api/attempts/" + id).cookie(session.jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answerText").value(ANSWER_ONE))
                .andExpect(jsonPath("$.betterAnswer").value(body.path("betterAnswer").asText()))
                .andExpect(jsonPath("$.suggestions.length()").value(body.path("suggestions").size()));
    }

    // ---------- history ----------

    @Test
    void historyIsPagedNewestFirst() throws Exception {
        Session session = signedIn("ana@example.com");
        long first = createAndGetId(session, ANSWER_ONE);
        long second = createAndGetId(session, ANSWER_TWO);
        long third = createAndGetId(session, ANSWER_ONE + " I also helped two new team members.");

        MvcResult page0 = getAttempts(session, "page", "0", "size", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(false))
                .andReturn();
        JsonNode content0 = objectMapper.readTree(page0.getResponse().getContentAsString()).path("content");
        assertThat(content0).hasSize(2);
        assertThat(content0.get(0).path("id").asLong()).isEqualTo(third);
        assertThat(content0.get(1).path("id").asLong()).isEqualTo(second);
        assertThat(content0.get(0).path("questionText").asText()).isEqualTo("Tell me about yourself.");
        assertThat(content0.get(0).path("answerText").isMissingNode()).isTrue();

        MvcResult page1 = getAttempts(session, "page", "1", "size", "2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.last").value(true))
                .andReturn();
        JsonNode content1 = objectMapper.readTree(page1.getResponse().getContentAsString()).path("content");
        assertThat(content1).hasSize(1);
        assertThat(content1.get(0).path("id").asLong()).isEqualTo(first);
    }

    @Test
    void historyDefaultsToFirstPageOfTen() throws Exception {
        Session session = signedIn("ana@example.com");
        createAndGetId(session, ANSWER_ONE);

        getAttempts(session)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void invalidPagingParametersReturn400() throws Exception {
        Session session = signedIn("ana@example.com");

        getAttempts(session, "page", "-1")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.page").isNotEmpty());

        getAttempts(session, "size", "0")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.size").isNotEmpty());

        getAttempts(session, "size", "51")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.size").isNotEmpty());
    }

    @Test
    void malformedAttemptIdReturns400() throws Exception {
        Session session = signedIn("ana@example.com");

        mockMvc.perform(get("/api/attempts/abc").cookie(session.jwt()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
    }

    // ---------- delete ----------

    @Test
    void deleteRemovesOwnedAttemptThenReturns404() throws Exception {
        Session session = signedIn("ana@example.com");
        long id = createAndGetId(session, ANSWER_ONE);

        deleteAttempt(session, Long.toString(id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/attempts/" + id).cookie(session.jwt()))
                .andExpect(status().isNotFound());
        getAttempts(session)
                .andExpect(jsonPath("$.totalElements").value(0));
        assertThat(attemptRepository.count()).isZero();
    }

    @Test
    void deleteMissingAttemptReturns404() throws Exception {
        Session session = signedIn("ana@example.com");

        deleteAttempt(session, "424242")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    // ---------- isolation ----------

    @Test
    void usersCanOnlyReadAndDeleteTheirOwnAttempts() throws Exception {
        Session ana = signedIn("ana@example.com");
        Session ben = signedIn("ben@example.com");
        long anaAttempt = createAndGetId(ana, ANSWER_ONE);

        // Ben cannot read Ana's attempt.
        mockMvc.perform(get("/api/attempts/" + anaAttempt).cookie(ben.jwt()))
                .andExpect(status().isNotFound());

        // Ben cannot delete Ana's attempt.
        deleteAttempt(ben, Long.toString(anaAttempt))
                .andExpect(status().isNotFound());
        assertThat(attemptRepository.count()).isEqualTo(1);

        // Ben's history and progress are empty.
        getAttempts(ben)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/progress").cookie(ben.jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAttempts").value(0));

        // Ana still sees her attempt.
        mockMvc.perform(get("/api/attempts/" + anaAttempt).cookie(ana.jwt()))
                .andExpect(status().isOk());
    }

    // ---------- progress ----------

    @Test
    void progressSummarizesScoresPerCategoryAndTrend() throws Exception {
        Session session = signedIn("ana@example.com");
        MvcResult first = postAttempt(session, introductionQuestionId, ANSWER_ONE)
                .andExpect(status().isCreated()).andReturn();
        MvcResult second = postAttempt(session, introductionQuestionId, ANSWER_TWO)
                .andExpect(status().isCreated()).andReturn();
        JsonNode a = objectMapper.readTree(first.getResponse().getContentAsString());
        JsonNode b = objectMapper.readTree(second.getResponse().getContentAsString());

        MvcResult progressResult = mockMvc.perform(get("/api/progress").cookie(session.jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAttempts").value(2))
                .andReturn();
        JsonNode progress = objectMapper.readTree(progressResult.getResponse().getContentAsString());

        double expectedClarity = (a.path("clarityScore").asDouble() + b.path("clarityScore").asDouble()) / 2.0;
        double expectedStructure = (a.path("structureScore").asDouble() + b.path("structureScore").asDouble()) / 2.0;
        double expectedLength = (a.path("lengthScore").asDouble() + b.path("lengthScore").asDouble()) / 2.0;
        double expectedOverall = (expectedClarity + expectedStructure + expectedLength) / 3.0;

        assertThat(progress.path("averageScores").path("clarity").asDouble()).isCloseTo(expectedClarity, within(0.06));
        assertThat(progress.path("averageScores").path("structure").asDouble()).isCloseTo(expectedStructure, within(0.06));
        assertThat(progress.path("averageScores").path("length").asDouble()).isCloseTo(expectedLength, within(0.06));
        assertThat(progress.path("averageScores").path("overall").asDouble()).isCloseTo(expectedOverall, within(0.06));

        JsonNode categories = progress.path("byCategory");
        assertThat(categories).hasSize(1);
        assertThat(categories.get(0).path("category").asText()).isEqualTo("Introduction");
        assertThat(categories.get(0).path("attempts").asInt()).isEqualTo(2);

        JsonNode trend = progress.path("recentTrend");
        assertThat(trend).hasSize(2);
        assertThat(trend.get(0).path("attemptId").asLong()).isEqualTo(a.path("id").asLong());
        assertThat(trend.get(1).path("attemptId").asLong()).isEqualTo(b.path("id").asLong());
        assertThat(trend.get(0).path("overallScore").asDouble())
                .isCloseTo(a.path("averageScore").asDouble(), within(0.001));
    }

    @Test
    void progressWithoutAttemptsReturnsZerosAndEmptyLists() throws Exception {
        Session session = signedIn("ana@example.com");

        mockMvc.perform(get("/api/progress").cookie(session.jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAttempts").value(0))
                .andExpect(jsonPath("$.averageScores.clarity").value(0.0))
                .andExpect(jsonPath("$.averageScores.structure").value(0.0))
                .andExpect(jsonPath("$.averageScores.length").value(0.0))
                .andExpect(jsonPath("$.averageScores.overall").value(0.0))
                .andExpect(jsonPath("$.byCategory.length()").value(0))
                .andExpect(jsonPath("$.recentTrend.length()").value(0));
    }

    @Test
    void progressRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/progress"))
                .andExpect(status().isUnauthorized());
    }

    // ---------- rate limit ----------

    @Test
    void attemptSubmissionsAreRateLimitedPerUser() throws Exception {
        Session session = signedIn("ana@example.com");
        // The test profile allows 10 submissions per minute per user.
        for (int i = 0; i < 10; i++) {
            postAttempt(session, introductionQuestionId, ANSWER_ONE).andExpect(status().isCreated());
        }

        postAttempt(session, introductionQuestionId, ANSWER_TWO)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

        assertThat(attemptRepository.count()).isEqualTo(10);

        // Reading history still works; it uses a different counter.
        getAttempts(session)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(10));
    }

    @Test
    void attemptEndpointsAppearInApiDocs() throws Exception {
        JsonNode docs = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        assertThat(docs.path("paths").has("/api/attempts")).isTrue();
        assertThat(docs.path("paths").has("/api/attempts/{id}")).isTrue();
        assertThat(docs.path("paths").has("/api/progress")).isTrue();
    }
}
