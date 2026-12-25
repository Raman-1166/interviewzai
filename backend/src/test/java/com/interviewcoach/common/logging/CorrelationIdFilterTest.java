package com.interviewcoach.common.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.FilterChain;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void propagatesSafeRequestIdAndClearsMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/questions");
        request.addHeader(CorrelationIdFilter.HEADER_REQUEST_ID, "req-12345678-abcd");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> seenRequestId = new AtomicReference<>();
        AtomicReference<String> seenTraceId = new AtomicReference<>();

        FilterChain chain = (req, res) -> {
            seenRequestId.set(MDC.get(CorrelationIdFilter.MDC_REQUEST_ID));
            seenTraceId.set(MDC.get(CorrelationIdFilter.MDC_TRACE_ID));
            ((MockHttpServletResponse) res).setStatus(200);
        };

        filter.doFilter(request, response, chain);

        assertThat(seenRequestId.get()).isEqualTo("req-12345678-abcd");
        assertThat(seenTraceId.get()).isEqualTo("req-12345678-abcd");
        assertThat(response.getHeader(CorrelationIdFilter.HEADER_REQUEST_ID)).isEqualTo("req-12345678-abcd");
        assertThat(MDC.get(CorrelationIdFilter.MDC_REQUEST_ID)).isNull();
        assertThat(MDC.get(CorrelationIdFilter.MDC_TRACE_ID)).isNull();
        assertThat(MDC.get(CorrelationIdFilter.MDC_PATH)).isNull();
    }

    @Test
    void replacesUnsafeHeaderAndCleansUpOnException() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.addHeader(CorrelationIdFilter.HEADER_REQUEST_ID, "bad\r\ninjected-header");
        MockHttpServletResponse response = new MockHttpServletResponse();

        FilterChain failingChain = (req, res) -> {
            throw new IllegalStateException("boom");
        };

        assertThatThrownBy(() -> filter.doFilter(request, response, failingChain))
                .isInstanceOf(IllegalStateException.class);

        String generated = response.getHeader(CorrelationIdFilter.HEADER_REQUEST_ID);
        assertThat(generated).isNotBlank().doesNotContain("\r", "\n", "bad");
        assertThat(MDC.get(CorrelationIdFilter.MDC_REQUEST_ID)).isNull();
        assertThat(MDC.get(CorrelationIdFilter.MDC_TRACE_ID)).isNull();
    }
}
