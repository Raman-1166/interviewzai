package com.hrroundtrainer.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrroundtrainer.ai.AiFeedbackService;
import com.hrroundtrainer.ai.MockAiFeedbackService;
import com.hrroundtrainer.ai.OpenAiCompatibleAiFeedbackService;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiConfigTest {

    private final AiConfig aiConfig = new AiConfig();
    private final ObjectMapper objectMapper = new ObjectMapper();

    private static AppProperties properties(String provider, String baseUrl, String apiKey, String model) {
        return new AppProperties(
                new AppProperties.Jwt("unit-test-secret-key-that-is-long-enough-for-hs256", 120),
                new AppProperties.Cookie(true, "Strict", "JWT"),
                new AppProperties.Cors("http://localhost:3000"),
                new AppProperties.RateLimit(true, 10, 60, 10),
                new AppProperties.Swagger(true),
                new AppProperties.Ai(provider, baseUrl, apiKey, model, 20, 2, 250));
    }

    @Test
    void mockProviderIsSelectedByDefault() {
        AiFeedbackService service = aiConfig.aiFeedbackService(
                properties("mock", "", "", ""), objectMapper, RestClient.builder());

        assertThat(service).isInstanceOf(MockAiFeedbackService.class);
        assertThat(service.providerName()).isEqualTo("mock");
    }

    @Test
    void openAiCompatibleProviderIsSelectedWithItsSettings() {
        AiFeedbackService service = aiConfig.aiFeedbackService(
                properties("OpenAI-Compatible", "https://api.example.com/v1", "key", "model"),
                objectMapper, RestClient.builder());

        assertThat(service).isInstanceOf(OpenAiCompatibleAiFeedbackService.class);
        assertThat(service.providerName()).isEqualTo("openai-compatible");
    }

    @Test
    void openAiCompatibleProviderNeedsAllSettings() {
        assertThatThrownBy(() -> aiConfig.aiFeedbackService(
                properties("openai-compatible", "", "key", "model"), objectMapper, RestClient.builder()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AI_BASE_URL");
    }

    @Test
    void unknownProviderFailsAtStartup() {
        assertThatThrownBy(() -> aiConfig.aiFeedbackService(
                properties("magic", "", "", ""), objectMapper, RestClient.builder()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AI_PROVIDER");
    }
}
