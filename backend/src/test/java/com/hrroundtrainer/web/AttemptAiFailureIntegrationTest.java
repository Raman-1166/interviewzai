package com.hrroundtrainer.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrroundtrainer.ai.AiFeedbackService;
import com.hrroundtrainer.ai.AiProviderException;
import com.hrroundtrainer.ai.FeedbackResult;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks the API behaviour when the AI provider fails. A failing provider replaces the normal one.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AttemptAiFailureIntegrationTest.FailingAiConfig.class)
class AttemptAiFailureIntegrationTest {

    @TestConfiguration
    static class FailingAiConfig {

        @Bean
        @Primary
        AiFeedbackService failingAiFeedbackService() {
            return new AiFeedbackService() {
                @Override
                public FeedbackResult evaluate(String question, String answer) {
                    throw new AiProviderException(AiProviderException.PROVIDER_ERROR,
                            "The AI provider did not respond after 3 attempt(s). Try again later.");
                }

                @Override
                public String providerName() {
                    return "failing-test-provider";
                }
            };
        }
    }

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

    @BeforeEach
    void resetState() {
        attemptRepository.deleteAll();
        userRepository.deleteAll();
        rateLimiter.reset();
    }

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

    @Test
    void providerFailureReturns502WithClearErrorAndSavesNoAttempt() throws Exception {
        String registerBody = objectMapper.writeValueAsString(Map.of(
                "email", "ana@example.com",
                "password", "S3curePassw0rd!",
                "displayName", "Ana"));
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isCreated())
                .andReturn();
        String jwt = cookieValue(registered, JwtCookieFilter.COOKIE_NAME);
        String xsrf = cookieValue(registered, "XSRF-TOKEN");
        assertThat(jwt).isNotBlank();
        assertThat(xsrf).isNotBlank();

        Question question = questionRepository.findByCategoryIgnoreCaseOrderByIdAsc("Introduction").get(0);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("questionId", question.getId());
        body.put("answer", "I am a Java developer with four years of experience in banking software.");

        mockMvc.perform(post("/api/attempts")
                        .cookie(new Cookie(JwtCookieFilter.COOKIE_NAME, jwt), new Cookie("XSRF-TOKEN", xsrf))
                        .header("X-XSRF-TOKEN", xsrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("AI_PROVIDER_ERROR"))
                .andExpect(jsonPath("$.message").value(
                        "The AI provider did not respond after 3 attempt(s). Try again later."));

        assertThat(attemptRepository.count()).isZero();
    }
}
