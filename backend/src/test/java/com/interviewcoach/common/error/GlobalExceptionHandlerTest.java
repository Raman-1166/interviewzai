package com.interviewcoach.common.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-25T10:00:00Z"), ZoneOffset.UTC);
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mockMvc = MockMvcBuilders.standaloneSetup(new DummyController())
                .setControllerAdvice(new GlobalExceptionHandler(fixedClock))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                .build();
        MDC.clear();
    }

    @Test
    void formatsApiExceptionWithTraceId() throws Exception {
        MDC.put("traceId", "trace-abc-123");
        try {
            mockMvc.perform(get("/test/api-error"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"))
                    .andExpect(jsonPath("$.message").value("Please verify your email first."))
                    .andExpect(jsonPath("$.traceId").value("trace-abc-123"))
                    .andExpect(jsonPath("$.timestamp").value("2026-12-25T10:00:00Z"));
        } finally {
            MDC.clear();
        }
    }

    @Test
    void formatsBeanValidationErrors() throws Exception {
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.name").value("name is required"));
    }

    @Test
    void hidesInternalExceptionDetailsAndStackTrace() throws Exception {
        mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred."))
                .andExpect(jsonPath("$.fieldErrors").doesNotExist());
    }

    @Test
    void handlesMalformedJson() throws Exception {
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @RestController
    static class DummyController {
        record SampleBody(@NotBlank(message = "name is required") String name) {
        }

        @GetMapping("/test/api-error")
        void apiError() {
            throw new ApiException(ErrorCode.EMAIL_NOT_VERIFIED, "Please verify your email first.");
        }

        @PostMapping("/test/validate")
        void validate(@Valid @RequestBody SampleBody body) {
        }

        @GetMapping("/test/boom")
        void boom() {
            throw new RuntimeException("sensitive db host=10.0.0.5 email=secret@example.com");
        }
    }
}
