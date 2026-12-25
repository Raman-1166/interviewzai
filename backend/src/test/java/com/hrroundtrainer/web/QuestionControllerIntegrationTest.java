package com.hrroundtrainer.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrroundtrainer.ratelimit.RateLimiter;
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

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class QuestionControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private RateLimiter rateLimiter;

    @BeforeEach
    void resetState() {
        userRepository.deleteAll();
        rateLimiter.reset();
    }

    private String signedInJwt() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "email", "ana@example.com",
                "password", "S3curePassw0rd!",
                "displayName", "Ana"));
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        for (String setCookie : result.getResponse().getHeaders(HttpHeaders.SET_COOKIE)) {
            String pair = setCookie.split(";", 2)[0];
            int separator = pair.indexOf('=');
            if (separator > 0 && pair.substring(0, separator).trim().equals(JwtCookieFilter.COOKIE_NAME)) {
                return pair.substring(separator + 1).trim();
            }
        }
        throw new IllegalStateException("Register response has no JWT cookie");
    }

    @Test
    void listRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/questions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void categoriesRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/questions/categories"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listReturnsAllSeedQuestionsWithExpectedShape() throws Exception {
        String jwt = signedInJwt();

        MvcResult result = mockMvc.perform(get("/api/questions").cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode questions = objectMapper.readTree(result.getResponse().getContentAsString());
        long stored = questionRepository.count();
        assertThat(stored).isEqualTo(24);
        assertThat(questions.isArray()).isTrue();
        assertThat(questions).hasSize((int) stored);

        JsonNode first = questions.get(0);
        assertThat(first.path("id").isNumber()).isTrue();
        assertThat(first.path("category").isTextual()).isTrue();
        assertThat(first.path("questionText").isTextual()).isTrue();
        assertThat(first.size()).isEqualTo(3);

        List<String> texts = new java.util.ArrayList<>();
        questions.forEach(node -> texts.add(node.path("questionText").asText()));
        assertThat(texts).contains("Tell me about yourself.", "Why do you want this role?");
    }

    @Test
    void listIsSortedByCategoryThenId() throws Exception {
        String jwt = signedInJwt();

        MvcResult result = mockMvc.perform(get("/api/questions").cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode questions = objectMapper.readTree(result.getResponse().getContentAsString());

        for (int i = 1; i < questions.size(); i++) {
            JsonNode previous = questions.get(i - 1);
            JsonNode current = questions.get(i);
            int categoryOrder = previous.path("category").asText().compareTo(current.path("category").asText());
            assertThat(categoryOrder).isLessThanOrEqualTo(0);
            if (categoryOrder == 0) {
                assertThat(previous.path("id").asLong()).isLessThan(current.path("id").asLong());
            }
        }
    }

    @Test
    void listFiltersByCategory() throws Exception {
        String jwt = signedInJwt();

        MvcResult result = mockMvc.perform(get("/api/questions")
                        .param("category", "Introduction")
                        .cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode questions = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(questions).hasSize(5);
        questions.forEach(node -> assertThat(node.path("category").asText()).isEqualTo("Introduction"));
        assertThat(questions.get(0).path("questionText").asText()).isEqualTo("Tell me about yourself.");
    }

    @Test
    void categoryFilterIgnoresCaseAndSurroundingSpaces() throws Exception {
        String jwt = signedInJwt();

        MvcResult result = mockMvc.perform(get("/api/questions")
                        .param("category", "  introduction ")
                        .cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode questions = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(questions).hasSize(5);
        questions.forEach(node -> assertThat(node.path("category").asText()).isEqualTo("Introduction"));
    }

    @Test
    void unknownCategoryReturnsEmptyList() throws Exception {
        String jwt = signedInJwt();

        mockMvc.perform(get("/api/questions")
                        .param("category", "Does Not Exist")
                        .cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void categoryLongerThan80CharactersReturns400() throws Exception {
        String jwt = signedInJwt();

        mockMvc.perform(get("/api/questions")
                        .param("category", "x".repeat(81))
                        .cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.category").isNotEmpty());
    }

    @Test
    void categoriesReturnsFiveCategoriesWithCountsThatSumTo24() throws Exception {
        String jwt = signedInJwt();

        MvcResult result = mockMvc.perform(get("/api/questions/categories")
                        .cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode categories = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(categories).hasSize(5);

        long total = 0;
        for (JsonNode category : categories) {
            assertThat(category.path("name").isTextual()).isTrue();
            assertThat(category.path("count").asInt()).isGreaterThan(0);
            total += category.path("count").asLong();
        }
        assertThat(total).isEqualTo(24);

        assertThat(categories.get(0).path("name").asText()).isEqualTo("Behavioural (STAR)");
        assertThat(categories.get(0).path("count").asInt()).isEqualTo(5);
        assertThat(categories.get(1).path("name").asText()).isEqualTo("Career & Goals");
        assertThat(categories.get(2).path("name").asText()).isEqualTo("Introduction");
        assertThat(categories.get(3).path("name").asText()).isEqualTo("Motivation & Fit");
        assertThat(categories.get(3).path("count").asInt()).isEqualTo(4);
        assertThat(categories.get(4).path("name").asText()).isEqualTo("Teamwork & Conflict");
    }

    @Test
    void questionEndpointsAppearInApiDocs() throws Exception {
        JsonNode docs = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        assertThat(docs.path("paths").has("/api/questions")).isTrue();
        assertThat(docs.path("paths").has("/api/questions/categories")).isTrue();
    }
}
