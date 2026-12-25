package com.interviewcoach.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.common.error.ErrorResponse;
import com.interviewcoach.common.logging.CorrelationIdFilter;
import com.interviewcoach.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> AUTH_PATHS = Set.of(
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password",
            "/api/v1/auth/verify-email",
            "/api/v1/auth/resend-verification"
    );

    private static final Pattern AI_MUTATION_PATH = Pattern.compile(
            "^/api/v1/(resumes|training/attempts|interviews/[^/]+/answers)$");

    private final AppProperties.RateLimit props;
    private final RedisRateLimiter limiter;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RateLimitFilter(AppProperties properties, RedisRateLimiter limiter, ObjectMapper objectMapper, Clock clock) {
        this.props = properties.rateLimit();
        this.limiter = limiter;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!props.enabled()) {
            filterChain.doFilter(request, response);
            return;
        }
        String path = request.getRequestURI();
        if (!path.startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }

        String method = request.getMethod();
        String clientIp = safeIp(request.getRemoteAddr());
        String actorKey = resolveActorKey(clientIp);

        String bucket;
        int limit;
        if ("POST".equals(method) && AUTH_PATHS.contains(path)) {
            bucket = "rl:auth:" + clientIp;
            limit = props.authPerMinute();
        } else if ("POST".equals(method) && AI_MUTATION_PATH.matcher(path).matches()) {
            bucket = "rl:ai:" + actorKey;
            limit = props.aiPerMinute();
        } else {
            bucket = "rl:api:" + actorKey;
            limit = props.apiPerMinute();
        }

        RedisRateLimiter.RateLimitDecision decision = limiter.check(bucket, limit);
        if (!decision.allowed()) {
            response.setStatus(ErrorCode.RATE_LIMITED.status().value());
            response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            ErrorResponse body = ErrorResponse.of(
                    ErrorCode.RATE_LIMITED,
                    "Too many requests. Please wait and try again.",
                    MDC.get(CorrelationIdFilter.MDC_TRACE_ID),
                    null,
                    clock.instant()
            );
            objectMapper.writeValue(response.getWriter(), body);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static String resolveActorKey(String clientIp) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
            return "u:" + principal.id();
        }
        return "ip:" + clientIp;
    }

    private static String safeIp(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return "unknown";
        }
        return remoteAddr.replaceAll("[^A-Za-z0-9:.]", "");
    }
}
