package com.interviewcoach.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import net.logstash.logback.composite.loggingevent.LogLevelJsonProvider;
import net.logstash.logback.composite.loggingevent.LoggingEventPatternJsonProvider;
import net.logstash.logback.encoder.LoggingEventCompositeJsonEncoder;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class LogbackJsonMaskingTest {

    @Test
    void jsonPatternEncoderMasksPiiAndEmitsValidEscapedJson() throws Exception {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        context.putProperty("dummy", "val");
        Logger logger = context.getLogger("com.interviewcoach.test");

        LoggingEventCompositeJsonEncoder encoder = new LoggingEventCompositeJsonEncoder();
        encoder.setContext(context);

        LoggingEventPatternJsonProvider patternProvider = new LoggingEventPatternJsonProvider();
        patternProvider.setContext(context);
        patternProvider.setPattern("{\"message\":\"%maskedMsg\"}");

        // Ensure Logback pattern layout recognizes the custom conversionRule.
        ch.qos.logback.classic.PatternLayout.DEFAULT_CONVERTER_MAP.put(
                "maskedMsg", PiiMaskingConverter.class.getName());

        encoder.getProviders().addProvider(new LogLevelJsonProvider());
        encoder.getProviders().addProvider(patternProvider);
        encoder.start();

        LoggingEvent event = new LoggingEvent(
                "fqcn", logger, Level.INFO,
                "failed \"quote\" for user@example.com password=topsecret",
                null, null
        );
        String json = new String(encoder.encode(event), StandardCharsets.UTF_8);
        JsonNode node = new ObjectMapper().readTree(json);

        assertThat(node.get("level").asText()).isEqualTo("INFO");
        assertThat(node.get("message").asText())
                .contains("\"quote\"")
                .contains("[REDACTED_EMAIL]")
                .contains("password=[REDACTED]")
                .doesNotContain("user@example.com")
                .doesNotContain("topsecret");
        encoder.stop();
    }

    @Test
    void throwableConverterMasksPiiInExceptionMessages() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        Logger logger = context.getLogger("com.interviewcoach.test.throwable");

        PiiMaskingThrowableConverter converter = new PiiMaskingThrowableConverter();
        converter.setContext(context);
        converter.start();

        LoggingEvent event = new LoggingEvent(
                "fqcn", logger, Level.ERROR,
                "boom",
                new RuntimeException("lookup failed for secret@example.com api_key=sk-999"),
                null
        );
        String rendered = converter.convert(event);
        assertThat(rendered)
                .contains("[REDACTED_EMAIL]")
                .contains("api_key=[REDACTED]")
                .doesNotContain("secret@example.com")
                .doesNotContain("sk-999");
        converter.stop();
    }
}
