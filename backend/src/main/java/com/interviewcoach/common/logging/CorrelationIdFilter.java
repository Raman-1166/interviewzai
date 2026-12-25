package com.interviewcoach.common.logging;

import com.interviewcoach.common.id.UuidV7;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Assigns a sanitized correlation ID to every request, echoes X-Request-Id, and writes
 * one PII-free structured completion log line (no query string, body, or headers).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String HEADER_REQUEST_ID = "X-Request-Id";
    public static final String MDC_REQUEST_ID = "requestId";
    public static final String MDC_TRACE_ID = "traceId";
    public static final String MDC_METHOD = "method";
    public static final String MDC_PATH = "path";
    public static final String MDC_STATUS = "status";
    public static final String MDC_LATENCY_MS = "latencyMs";

    private static final Logger log = LoggerFactory.getLogger(CorrelationIdFilter.class);
    private static final Pattern SAFE_REQUEST_ID = Pattern.compile("^[A-Za-z0-9\\-_]{8,64}$");

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        long startNanos = System.nanoTime();
        String requestId = resolveRequestId(request.getHeader(HEADER_REQUEST_ID));
        String existingTraceId = MDC.get(MDC_TRACE_ID);
        String traceId = (existingTraceId != null && !existingTraceId.isBlank()) ? existingTraceId : requestId;
        String safePath = sanitizePath(request.getRequestURI());

        MDC.put(MDC_REQUEST_ID, requestId);
        MDC.put(MDC_TRACE_ID, traceId);
        MDC.put(MDC_METHOD, request.getMethod());
        MDC.put(MDC_PATH, safePath);
        response.setHeader(HEADER_REQUEST_ID, requestId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            long latencyMs = (System.nanoTime() - startNanos) / 1_000_000L;
            MDC.put(MDC_STATUS, String.valueOf(response.getStatus()));
            MDC.put(MDC_LATENCY_MS, String.valueOf(latencyMs));
            if (!safePath.startsWith("/actuator/health")) {
                log.info("http_request_completed");
            }
            MDC.remove(MDC_REQUEST_ID);
            if (existingTraceId == null || existingTraceId.isBlank()) {
                MDC.remove(MDC_TRACE_ID);
            }
            MDC.remove(MDC_METHOD);
            MDC.remove(MDC_PATH);
            MDC.remove(MDC_STATUS);
            MDC.remove(MDC_LATENCY_MS);
        }
    }

    private static String resolveRequestId(String header) {
        if (header != null && SAFE_REQUEST_ID.matcher(header.trim()).matches()) {
            return header.trim();
        }
        return UuidV7.generate().toString();
    }

    private static String sanitizePath(String uri) {
        if (uri == null || uri.isBlank()) {
            return "/";
        }
        return uri.length() > 200 ? uri.substring(0, 200) : uri;
    }
}
