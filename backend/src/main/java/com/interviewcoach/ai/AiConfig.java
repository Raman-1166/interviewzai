package com.interviewcoach.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.config.AppProperties;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class AiConfig {

    @Bean
    public AiProvider aiProvider(
            AppProperties properties,
            ObjectMapper objectMapper,
            ObjectProvider<MeterRegistry> meterRegistryProvider
    ) {
        AppProperties.Ai ai = properties.ai();
        if ("mock".equals(ai.provider())) {
            return new MockAiProvider();
        }
        validateOpenAiConfig(ai);

        Duration timeout = Duration.ofSeconds(ai.timeoutSeconds());
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);

        String baseUrl = ai.baseUrl().endsWith("/")
                ? ai.baseUrl().substring(0, ai.baseUrl().length() - 1)
                : ai.baseUrl();
        RestClient client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();

        CircuitBreakerRegistry cbRegistry = CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50.0f)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .permittedNumberOfCallsInHalfOpenState(2)
                .recordException(OpenAiCompatibleAiProvider::isTransientFailure)
                .build());
        MeterRegistry registry = meterRegistryProvider.getIfAvailable();
        if (registry != null) {
            TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(cbRegistry).bindTo(registry);
        }
        CircuitBreaker circuitBreaker = cbRegistry.circuitBreaker("aiProvider");

        Retry retry = Retry.of("aiProvider", RetryConfig.custom()
                .maxAttempts(1 + ai.maxRetries())
                .intervalFunction(IntervalFunction.ofExponentialRandomBackoff(
                        ai.retryBackoffMillis(), 2.0, 0.25))
                .retryOnException(OpenAiCompatibleAiProvider::isTransientFailure)
                .build());

        return new OpenAiCompatibleAiProvider(client, objectMapper, ai, circuitBreaker, retry);
    }

    static void validateOpenAiConfig(AppProperties.Ai ai) {
        if (ai.baseUrl() == null || ai.baseUrl().isBlank()) {
            throw new IllegalStateException("AI_BASE_URL is required when AI_PROVIDER=openai-compatible.");
        }
        if (ai.apiKey() == null || ai.apiKey().isBlank()) {
            throw new IllegalStateException("AI_API_KEY is required when AI_PROVIDER=openai-compatible.");
        }
        if (ai.model() == null || ai.model().isBlank()) {
            throw new IllegalStateException("AI_MODEL is required when AI_PROVIDER=openai-compatible.");
        }
    }
}
