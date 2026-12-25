package com.hrroundtrainer.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrroundtrainer.ai.AiFeedbackService;
import com.hrroundtrainer.ai.MockAiFeedbackService;
import com.hrroundtrainer.ai.OpenAiCompatibleAiFeedbackService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.util.Locale;

/**
 * Selects the AI feedback implementation from AI_PROVIDER:
 * "mock" (default, no key needed) or "openai-compatible" (needs AI_BASE_URL, AI_API_KEY, AI_MODEL).
 */
@Configuration
public class AiConfig {

    private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

    @Bean
    public AiFeedbackService aiFeedbackService(AppProperties properties, ObjectMapper objectMapper,
                                               RestClient.Builder restClientBuilder) {
        String provider = properties.ai().provider() == null
                ? "mock"
                : properties.ai().provider().trim().toLowerCase(Locale.ROOT);

        AiFeedbackService service = switch (provider) {
            case "mock" -> new MockAiFeedbackService();
            case "openai-compatible" -> new OpenAiCompatibleAiFeedbackService(
                    restClientBuilder, objectMapper, properties.ai());
            default -> throw new IllegalStateException(
                    "Unknown AI_PROVIDER '" + provider + "'. Use 'mock' or 'openai-compatible'.");
        };
        log.info("AI feedback provider: {}", service.providerName());
        return service;
    }
}
