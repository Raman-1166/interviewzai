package com.hrroundtrainer.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrroundtrainer.config.AppProperties;
import com.hrroundtrainer.exception.ErrorResponse;
import com.hrroundtrainer.security.UserPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Limits request rates:
 * - login and register: per client IP (authPerMinute)
 * - POST /api/attempts: per user (attemptsPerMinute), because each call can cost AI money
 * - all other API calls: per user when signed in, else per client IP (apiPerMinute)
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private final RateLimiter rateLimiter;
    private final AppProperties properties;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(RateLimiter rateLimiter, AppProperties properties, ObjectMapper objectMapper) {
        this.rateLimiter = rateLimiter;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (!properties.rateLimit().enabled() || !request.getRequestURI().startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        String method = request.getMethod();
        String ip = clientIp(request);
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UserPrincipal principal = authentication != null && authentication.getPrincipal() instanceof UserPrincipal p
                ? p : null;

        RateLimiter.Decision decision;
        if ("POST".equals(method) && (path.equals("/api/auth/login") || path.equals("/api/auth/register"))) {
            decision = rateLimiter.tryAcquire("auth:" + ip, properties.rateLimit().authPerMinute());
        } else if ("POST".equals(method) && path.equals("/api/attempts") && principal != null) {
            decision = rateLimiter.tryAcquire("attempts:user:" + principal.id(),
                    properties.rateLimit().attemptsPerMinute());
        } else if (principal != null) {
            decision = rateLimiter.tryAcquire("user:" + principal.id(), properties.rateLimit().apiPerMinute());
        } else {
            decision = rateLimiter.tryAcquire("anon:" + ip, properties.rateLimit().apiPerMinute());
        }

        if (!decision.allowed()) {
            log.warn("Rate limit hit: method={} path={} remote={} userId={}",
                    method, path, ip, principal == null ? null : principal.id());
            response.setStatus(429);
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(decision.retryAfterSeconds()));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), ErrorResponse.of(429, "RATE_LIMITED",
                    "Too many requests. Try again in " + decision.retryAfterSeconds() + " seconds."));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String clientIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
