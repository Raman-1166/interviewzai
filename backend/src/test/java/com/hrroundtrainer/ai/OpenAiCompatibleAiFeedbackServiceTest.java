package com.hrroundtrainer.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrroundtrainer.config.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenAiCompatibleAiFeedbackServiceTest {

    private static final String URL = "https://api.example.com/v1/chat/completions";
    private static final String QUESTION = "Tell me about yourself.";
    private static final String ANSWER = "I am a Java developer with four years of experience in banking software.";

    private final ObjectMapper objectMapper = new ObjectMapper();

    private RestClient.Builder builder;
    private MockRestServiceServer mockServer;
    private OpenAiCompatibleAiFeedbackService service;

    @BeforeEach
    void setUp() {
        builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();
        // Null request factory: keep the mock server factory bound to the builder.
        service = new OpenAiCompatibleAiFeedbackService(builder, objectMapper,
                ai("https://api.example.com/v1/", "test-key", "test-model", 5, 2, 0), null);
    }

    private static AppProperties.Ai ai(String baseUrl, String apiKey, String model,
                                       int timeoutSeconds, int maxRetries, long backoff) {
        return new AppProperties.Ai("openai-compatible", baseUrl, apiKey, model,
                timeoutSeconds, maxRetries, backoff);
    }

    private String chatCompletion(String content) throws JsonProcessingException {
        Map<String, Object> message = Map.of("role", "assistant", "content", content);
        Map<String, Object> choice = Map.of("index", 0, "message", message);
        return objectMapper.writeValueAsString(Map.of("choices", List.of(choice)));
    }

    private String validContent() throws JsonProcessingException {
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("clarityScore", 8);
        content.put("structureScore", 7);
        content.put("lengthScore", 9);
        content.put("suggestions", List.of("Add the result of your last project.", "Keep sentences short."));
        content.put("betterAnswer", "I am a Java developer with four years of experience in banking software.");
        return objectMapper.writeValueAsString(content);
    }

    @Test
    void providerNameIsOpenAiCompatible() {
        assertThat(service.providerName()).isEqualTo("openai-compatible");
    }

    @Test
    void validResponseIsParsedAndRequestHasModelAuthAndDelimitedAnswer() throws Exception {
        mockServer.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-key"))
                .andExpect(jsonPath("$.model").value("test-model"))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[0].content").value(containsString("Never invent experience")))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.messages[1].content").value(containsString(QUESTION)))
                .andExpect(jsonPath("$.messages[1].content").value(
                        containsString("<<<ANSWER_START>>>\n" + ANSWER + "\n<<<ANSWER_END>>>")))
                .andRespond(withSuccess(chatCompletion(validContent()), MediaType.APPLICATION_JSON));

        FeedbackResult result = service.evaluate(QUESTION, ANSWER);

        assertThat(result.clarityScore()).isEqualTo(8);
        assertThat(result.structureScore()).isEqualTo(7);
        assertThat(result.lengthScore()).isEqualTo(9);
        assertThat(result.suggestions()).containsExactly(
                "Add the result of your last project.", "Keep sentences short.");
        assertThat(result.betterAnswer()).startsWith("I am a Java developer");
        mockServer.verify();
    }

    @Test
    void contentWrappedInMarkdownFenceIsAccepted() throws Exception {
        String fenced = "```json\n" + validContent() + "\n```";
        mockServer.expect(requestTo(URL))
                .andRespond(withSuccess(chatCompletion(fenced), MediaType.APPLICATION_JSON));

        FeedbackResult result = service.evaluate(QUESTION, ANSWER);

        assertThat(result.clarityScore()).isEqualTo(8);
        mockServer.verify();
    }

    @Test
    void moreThanFiveSuggestionsAreCutToFive() throws Exception {
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("clarityScore", 5);
        content.put("structureScore", 5);
        content.put("lengthScore", 5);
        content.put("suggestions", List.of("One", "Two", "Three", "Four", "Five", "Six", "Seven"));
        content.put("betterAnswer", "A better answer.");
        mockServer.expect(requestTo(URL))
                .andRespond(withSuccess(chatCompletion(objectMapper.writeValueAsString(content)),
                        MediaType.APPLICATION_JSON));

        FeedbackResult result = service.evaluate(QUESTION, ANSWER);

        assertThat(result.suggestions()).containsExactly("One", "Two", "Three", "Four", "Five");
        mockServer.verify();
    }

    @Test
    void serverErrorIsRetriedAndThenSucceeds() throws Exception {
        service = serviceWithRetries(5, 2);
        mockServer.expect(ExpectedCount.times(2), requestTo(URL)).andRespond(withServerError());
        mockServer.expect(ExpectedCount.once(), requestTo(URL))
                .andRespond(withSuccess(chatCompletion(validContent()), MediaType.APPLICATION_JSON));

        FeedbackResult result = service.evaluate(QUESTION, ANSWER);

        assertThat(result.clarityScore()).isEqualTo(8);
        mockServer.verify();
    }

    @Test
    void rateLimitErrorIsRetried() throws Exception {
        service = serviceWithRetries(5, 1);
        mockServer.expect(ExpectedCount.once(), requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        mockServer.expect(ExpectedCount.once(), requestTo(URL))
                .andRespond(withSuccess(chatCompletion(validContent()), MediaType.APPLICATION_JSON));

        assertThat(service.evaluate(QUESTION, ANSWER).lengthScore()).isEqualTo(9);
        mockServer.verify();
    }

    @Test
    void clientErrorIsNotRetriedAndGivesClearMessage() {
        service = serviceWithRetries(5, 2);
        mockServer.expect(ExpectedCount.once(), requestTo(URL))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> service.evaluate(QUESTION, ANSWER))
                .isInstanceOf(AiProviderException.class)
                .hasMessageContaining("HTTP 401")
                .extracting(e -> ((AiProviderException) e).getCode())
                .isEqualTo(AiProviderException.PROVIDER_ERROR);
        mockServer.verify();
    }

    @Test
    void timeoutIsRetriedThenFailsWithClearMessage() {
        service = serviceWithRetries(5, 1);
        mockServer.expect(ExpectedCount.times(2), requestTo(URL))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> service.evaluate(QUESTION, ANSWER))
                .isInstanceOf(AiProviderException.class)
                .hasMessage("The AI provider did not respond after 2 attempt(s). Try again later.")
                .extracting(e -> ((AiProviderException) e).getCode())
                .isEqualTo(AiProviderException.PROVIDER_ERROR);
        mockServer.verify();
    }

    @Test
    void persistentServerErrorFailsAfterAllAttempts() {
        service = serviceWithRetries(5, 2);
        mockServer.expect(ExpectedCount.times(3), requestTo(URL)).andRespond(withServerError());

        assertThatThrownBy(() -> service.evaluate(QUESTION, ANSWER))
                .isInstanceOf(AiProviderException.class)
                .hasMessageContaining("after 3 attempt(s)");
        mockServer.verify();
    }

    static Stream<String> invalidContents() {
        List<String> cases = new ArrayList<>();
        cases.add("not json at all");
        cases.add("[]");
        cases.add("{}");
        cases.add("{\"clarityScore\":11,\"structureScore\":5,\"lengthScore\":5,\"suggestions\":[\"a\"],\"betterAnswer\":\"b\"}");
        cases.add("{\"clarityScore\":0,\"structureScore\":5,\"lengthScore\":5,\"suggestions\":[\"a\"],\"betterAnswer\":\"b\"}");
        cases.add("{\"clarityScore\":\"8\",\"structureScore\":5,\"lengthScore\":5,\"suggestions\":[\"a\"],\"betterAnswer\":\"b\"}");
        cases.add("{\"clarityScore\":7.5,\"structureScore\":5,\"lengthScore\":5,\"suggestions\":[\"a\"],\"betterAnswer\":\"b\"}");
        cases.add("{\"clarityScore\":8,\"structureScore\":5,\"lengthScore\":5,\"suggestions\":[],\"betterAnswer\":\"b\"}");
        cases.add("{\"clarityScore\":8,\"structureScore\":5,\"lengthScore\":5,\"suggestions\":[\"  \"],\"betterAnswer\":\"b\"}");
        cases.add("{\"clarityScore\":8,\"structureScore\":5,\"lengthScore\":5,\"betterAnswer\":\"b\"}");
        cases.add("{\"clarityScore\":8,\"structureScore\":5,\"lengthScore\":5,\"suggestions\":[\"a\"],\"betterAnswer\":\"   \"}");
        cases.add("{\"clarityScore\":8,\"structureScore\":5,\"lengthScore\":5,\"suggestions\":[\"a\"]}");
        return cases.stream();
    }

    @ParameterizedTest
    @MethodSource("invalidContents")
    void invalidModelContentIsRejectedAndNotRetried(String content) throws Exception {
        mockServer.expect(ExpectedCount.once(), requestTo(URL))
                .andRespond(withSuccess(chatCompletion(content), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.evaluate(QUESTION, ANSWER))
                .isInstanceOf(AiProviderException.class)
                .hasMessageContaining("invalid response")
                .extracting(e -> ((AiProviderException) e).getCode())
                .isEqualTo(AiProviderException.INVALID_RESPONSE);
        mockServer.verify();
    }

    @Test
    void responseWithoutChoicesIsRejected() {
        mockServer.expect(ExpectedCount.once(), requestTo(URL))
                .andRespond(withSuccess("{\"choices\":[]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.evaluate(QUESTION, ANSWER))
                .isInstanceOf(AiProviderException.class)
                .extracting(e -> ((AiProviderException) e).getCode())
                .isEqualTo(AiProviderException.INVALID_RESPONSE);
        mockServer.verify();
    }

    @Test
    void missingSettingsFailAtStartupWithTheEnvVarName() {
        RestClient.Builder builder = RestClient.builder();

        assertThatThrownBy(() -> new OpenAiCompatibleAiFeedbackService(builder, objectMapper,
                ai("https://api.example.com/v1", "  ", "model", 5, 1, 0)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AI_API_KEY");
        assertThatThrownBy(() -> new OpenAiCompatibleAiFeedbackService(builder, objectMapper,
                ai("", "key", "model", 5, 1, 0)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AI_BASE_URL");
        assertThatThrownBy(() -> new OpenAiCompatibleAiFeedbackService(builder, objectMapper,
                ai("https://api.example.com/v1", "key", null, 5, 1, 0)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AI_MODEL");
    }

    private OpenAiCompatibleAiFeedbackService serviceWithRetries(int timeoutSeconds, int maxRetries) {
        // Uses the same builder as the mock server, so the mock server still answers these calls.
        return new OpenAiCompatibleAiFeedbackService(builder, objectMapper,
                ai("https://api.example.com/v1", "test-key", "test-model", timeoutSeconds, maxRetries, 0), null);
    }
}
