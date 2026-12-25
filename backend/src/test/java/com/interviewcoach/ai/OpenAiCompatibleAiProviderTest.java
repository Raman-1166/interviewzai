package com.interviewcoach.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.config.AppProperties;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class OpenAiCompatibleAiProviderTest {

    private static final String VALID_CONTENT = """
            ```json
            {
              "relevanceScore": 9,
              "clarityScore": 8,
              "structureScore": 7,
              "lengthScore": 8,
              "resumeConsistencyScore": 9,
              "strengths": ["Clear outcome"],
              "improvementTips": ["Trim intro"],
              "missingStarParts": ["TASK"],
              "consistencyNotes": "Matches Java project",
              "betterAnswer": "Improved grounded answer."
            }
            ```
            """;

    private record Harness(OpenAiCompatibleAiProvider provider, MockRestServiceServer server, CircuitBreaker cb) {
    }

    private Harness createHarness(int maxRetries, int cbMinCalls) {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://ai.example/v1");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AppProperties.Ai props = new AppProperties.Ai(
                "openai-compatible", "https://ai.example/v1", "sk-test-key", "gpt-4o-mini", 5, maxRetries, 5);
        CircuitBreaker cb = CircuitBreaker.of("testCb", CircuitBreakerConfig.custom()
                .slidingWindowSize(cbMinCalls)
                .minimumNumberOfCalls(cbMinCalls)
                .failureRateThreshold(50.0f)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .recordException(OpenAiCompatibleAiProvider::isTransientFailure)
                .build());
        Retry retry = Retry.of("testRetry", RetryConfig.custom()
                .maxAttempts(1 + maxRetries)
                .waitDuration(Duration.ofMillis(1))
                .retryOnException(OpenAiCompatibleAiProvider::isTransientFailure)
                .build());
        return new Harness(new OpenAiCompatibleAiProvider(builder.build(), new ObjectMapper(), props, cb, retry), server, cb);
    }

    private static String wrapChatCompletion(String content) throws Exception {
        return new ObjectMapper().writeValueAsString(
                java.util.Map.of("choices", List.of(java.util.Map.of("message", java.util.Map.of("content", content)))));
    }

    @Test
    void parsesFencedJsonRecomputesOverallAndRetriesTransient503() throws Exception {
        Harness h = createHarness(1, 5);
        h.server().expect(requestTo("https://ai.example/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test-key"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        h.server().expect(requestTo("https://ai.example/v1/chat/completions"))
                .andRespond(withSuccess(wrapChatCompletion(VALID_CONTENT), MediaType.APPLICATION_JSON));

        AiModels.EvaluationResult res = h.provider().evaluateAnswer(new AiModels.EvaluationRequest(
                "Tell me about yourself.", null, "I built Java services.", 60, true, AiModels.ResumeContext.empty()));

        h.server().verify();
        assertThat(res.isDemoScore()).isFalse();
        // 9*0.25 + 8*0.20 + 7*0.20 + 8*0.15 + 9*0.20 = 2.25 + 1.6 + 1.4 + 1.2 + 1.8 = 8.25
        assertThat(res.overallScore()).isEqualTo(8.25);
        assertThat(res.betterAnswer()).isEqualTo("Improved grounded answer.");
    }

    @Test
    void doesNotRetryClient400AndRejectsInvalidSchemaScores() throws Exception {
        Harness h400 = createHarness(2, 5);
        h400.server().expect(requestTo("https://ai.example/v1/chat/completions"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> h400.provider().evaluateAnswer(new AiModels.EvaluationRequest(
                "Q", null, "A", 30, false, null)))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.AI_PROVIDER_ERROR);
        h400.server().verify(); // confirms exactly 1 call (no retry on 400)

        Harness hBad = createHarness(0, 5);
        String outOfRange = "{\"relevanceScore\":11,\"clarityScore\":8,\"structureScore\":8,\"lengthScore\":8,\"improvementTips\":[\"tip\"],\"betterAnswer\":\"ok\"}";
        hBad.server().expect(requestTo("https://ai.example/v1/chat/completions"))
                .andRespond(withSuccess(wrapChatCompletion(outOfRange), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> hBad.provider().evaluateAnswer(new AiModels.EvaluationRequest(
                "Q", null, "A", 30, false, null)))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.AI_INVALID_RESPONSE);
    }

    @Test
    void circuitBreakerOpensAfterRepeatedTransientFailures() {
        Harness h = createHarness(0, 3);
        for (int i = 0; i < 3; i++) {
            h.server().expect(requestTo("https://ai.example/v1/chat/completions"))
                    .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        }
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> h.provider().evaluateAnswer(new AiModels.EvaluationRequest(
                    "Q", null, "A", 30, false, null)))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(ErrorCode.AI_PROVIDER_ERROR);
        }
        assertThat(h.cb().getState()).isEqualTo(CircuitBreaker.State.OPEN);
        // Fourth call fails fast without hitting MockRestServiceServer
        assertThatThrownBy(() -> h.provider().evaluateAnswer(new AiModels.EvaluationRequest(
                "Q", null, "A", 30, false, null)))
                .isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.AI_PROVIDER_ERROR);
        h.server().verify();
    }

    @Test
    void aiConfigRejectsMissingOpenAiSettings() {
        assertThatThrownBy(() -> AiConfig.validateOpenAiConfig(
                new AppProperties.Ai("openai-compatible", "", "key", "model", 10, 1, 100)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> AiConfig.validateOpenAiConfig(
                new AppProperties.Ai("openai-compatible", "https://api.openai.com/v1", "", "model", 10, 1, 100)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> AiConfig.validateOpenAiConfig(
                new AppProperties.Ai("openai-compatible", "https://api.openai.com/v1", "key", "", 10, 1, 100)))
                .isInstanceOf(IllegalStateException.class);
    }
}
