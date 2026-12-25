package com.hrroundtrainer.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrroundtrainer.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Calls an OpenAI-compatible chat completions endpoint (for example OpenAI, Groq, Mistral or a local server).
 * Settings come from AI_BASE_URL, AI_API_KEY and AI_MODEL.
 * <ul>
 *   <li>Timeouts: connect and read timeout from AI_TIMEOUT_SECONDS.</li>
 *   <li>Retry: up to AI_MAX_RETRIES extra attempts on timeout, connection errors, HTTP 429 and HTTP 5xx.</li>
 *   <li>Validation: the JSON result must hold integer scores 1..10, 1..5 suggestions and a better answer.</li>
 * </ul>
 */
public class OpenAiCompatibleAiFeedbackService implements AiFeedbackService {

    public static final String PROVIDER = "openai-compatible";

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleAiFeedbackService.class);

    private static final int MAX_SUGGESTIONS = 5;
    private static final int MAX_SUGGESTION_LENGTH = 300;
    private static final int MAX_SUGGESTIONS_JSON_LENGTH = 2000;
    private static final int MAX_BETTER_ANSWER_LENGTH = 5000;

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String model;
    private final int maxRetries;
    private final long retryBackoffMillis;

    public OpenAiCompatibleAiFeedbackService(RestClient.Builder builder, ObjectMapper objectMapper,
                                             AppProperties.Ai config) {
        this(builder, objectMapper, config, createTimeoutRequestFactory(config));
    }

    /**
     * Package-private constructor for tests. A null requestFactory keeps the request factory that is
     * already set on the builder (for example a mock server).
     */
    OpenAiCompatibleAiFeedbackService(RestClient.Builder builder, ObjectMapper objectMapper,
                                      AppProperties.Ai config, ClientHttpRequestFactory requestFactory) {
        requireText(config.baseUrl(), "AI_BASE_URL");
        requireText(config.apiKey(), "AI_API_KEY");
        requireText(config.model(), "AI_MODEL");

        this.objectMapper = objectMapper;
        this.model = config.model().trim();
        this.maxRetries = Math.max(0, config.maxRetries());
        this.retryBackoffMillis = Math.max(0, config.retryBackoffMillis());

        String baseUrl = config.baseUrl().trim();
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }

        // The builder is a prototype bean, so changing it here is safe.
        RestClient.Builder configured = builder
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + config.apiKey().trim());
        if (requestFactory != null) {
            configured = configured.requestFactory(requestFactory);
        }
        this.restClient = configured.build();
    }

    private static ClientHttpRequestFactory createTimeoutRequestFactory(AppProperties.Ai config) {
        int timeoutSeconds = Math.max(1, config.timeoutSeconds());
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(timeoutSeconds));
        requestFactory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        return requestFactory;
    }

    @Override
    public String providerName() {
        return PROVIDER;
    }

    @Override
    public FeedbackResult evaluate(String question, String answer) {
        String requestBody = buildRequestBody(question, answer);

        for (int attempt = 1; attempt <= maxRetries + 1; attempt++) {
            try {
                String responseBody = restClient.post()
                        .uri("/chat/completions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .body(requestBody)
                        .retrieve()
                        .body(String.class);
                return parseResponse(responseBody);
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                if (status == 429 || status >= 500) {
                    log.warn("AI provider returned HTTP {} on attempt {}/{}", status, attempt, maxRetries + 1);
                    waitBeforeRetry(attempt);
                } else {
                    log.warn("AI provider rejected the request with HTTP {}", status);
                    throw new AiProviderException(AiProviderException.PROVIDER_ERROR,
                            "The AI provider rejected the request (HTTP " + status + "). Check the AI settings.");
                }
            } catch (ResourceAccessException e) {
                log.warn("AI provider call failed on attempt {}/{}: {}", attempt, maxRetries + 1, e.getMessage());
                waitBeforeRetry(attempt);
            }
        }

        throw new AiProviderException(AiProviderException.PROVIDER_ERROR,
                "The AI provider did not respond after " + (maxRetries + 1) + " attempt(s). Try again later.");
    }

    private void waitBeforeRetry(int attempt) {
        if (attempt > maxRetries || retryBackoffMillis <= 0) {
            return;
        }
        try {
            Thread.sleep(retryBackoffMillis * attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiProviderException(AiProviderException.PROVIDER_ERROR,
                    "The AI request was interrupted. Try again.");
        }
    }

    private String buildRequestBody(String question, String answer) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", 0.2);
        body.put("messages", List.of(
                Map.of("role", "system", "content", PromptBuilder.SYSTEM_PROMPT),
                Map.of("role", "user", "content", PromptBuilder.userMessage(question, answer))));
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new AiProviderException(AiProviderException.PROVIDER_ERROR, "Could not build the AI request.");
        }
    }

    private FeedbackResult parseResponse(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            throw invalid("the response body is empty");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(responseBody);
        } catch (JsonProcessingException e) {
            throw invalid("the response is not JSON");
        }

        JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
        if (!contentNode.isTextual() || contentNode.asText().isBlank()) {
            throw invalid("choices[0].message.content is missing");
        }

        JsonNode payload;
        try {
            payload = objectMapper.readTree(stripCodeFence(contentNode.asText().trim()));
        } catch (JsonProcessingException e) {
            throw invalid("the model content is not JSON");
        }
        if (payload == null || !payload.isObject()) {
            throw invalid("the model content is not a JSON object");
        }

        int clarity = readScore(payload, "clarityScore");
        int structure = readScore(payload, "structureScore");
        int length = readScore(payload, "lengthScore");
        List<String> suggestions = readSuggestions(payload);
        String betterAnswer = readBetterAnswer(payload);

        return new FeedbackResult(clarity, structure, length, suggestions, betterAnswer);
    }

    private int readScore(JsonNode payload, String field) {
        JsonNode node = payload.get(field);
        if (node == null || !node.isIntegralNumber()) {
            throw invalid(field + " must be an integer");
        }
        int value = node.intValue();
        if (value < 1 || value > 10) {
            throw invalid(field + " must be between 1 and 10");
        }
        return value;
    }

    private List<String> readSuggestions(JsonNode payload) {
        JsonNode node = payload.get("suggestions");
        if (node == null || !node.isArray() || node.isEmpty()) {
            throw invalid("suggestions must be a non-empty array");
        }
        List<String> suggestions = new ArrayList<>();
        for (JsonNode item : node) {
            if (!item.isTextual() || item.asText().isBlank()) {
                throw invalid("every suggestion must be a non-blank string");
            }
            String text = item.asText().trim();
            if (text.length() > MAX_SUGGESTION_LENGTH) {
                throw invalid("a suggestion is longer than " + MAX_SUGGESTION_LENGTH + " characters");
            }
            suggestions.add(text);
        }
        if (suggestions.size() > MAX_SUGGESTIONS) {
            suggestions = new ArrayList<>(suggestions.subList(0, MAX_SUGGESTIONS));
        }
        try {
            if (objectMapper.writeValueAsString(suggestions).length() > MAX_SUGGESTIONS_JSON_LENGTH) {
                throw invalid("suggestions are too long together");
            }
        } catch (JsonProcessingException e) {
            throw invalid("suggestions could not be stored");
        }
        return List.copyOf(suggestions);
    }

    private String readBetterAnswer(JsonNode payload) {
        JsonNode node = payload.get("betterAnswer");
        if (node == null || !node.isTextual() || node.asText().isBlank()) {
            throw invalid("betterAnswer must be a non-blank string");
        }
        String betterAnswer = node.asText().trim();
        if (betterAnswer.length() > MAX_BETTER_ANSWER_LENGTH) {
            throw invalid("betterAnswer is longer than " + MAX_BETTER_ANSWER_LENGTH + " characters");
        }
        return betterAnswer;
    }

    private static String stripCodeFence(String content) {
        if (!content.startsWith("```")) {
            return content;
        }
        String withoutOpening = content.substring(content.indexOf('\n') + 1);
        int closing = withoutOpening.lastIndexOf("```");
        return closing >= 0 ? withoutOpening.substring(0, closing).trim() : withoutOpening.trim();
    }

    private AiProviderException invalid(String reason) {
        log.warn("AI provider returned an invalid response: {}", reason);
        return new AiProviderException(AiProviderException.INVALID_RESPONSE,
                "The AI provider returned an invalid response. The attempt was not saved. Try again.");
    }

    private static void requireText(String value, String envName) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "AI_PROVIDER=openai-compatible needs " + envName + " to be set.");
        }
    }
}
