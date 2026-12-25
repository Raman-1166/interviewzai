package com.interviewcoach.security;

import com.interviewcoach.config.AppProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

/**
 * Issues and clears HttpOnly cookies. Refresh cookie path is scoped to /api/v1/auth so
 * both /refresh and /logout receive it while other endpoints do not.
 */
@Service
public class CookieService {

    private final AppProperties.Cookie cookieProps;
    private final Duration accessTtl;
    private final Duration refreshTtl;

    public CookieService(AppProperties properties) {
        this.cookieProps = properties.cookie();
        this.accessTtl = Duration.ofMinutes(properties.jwt().accessTtlMinutes());
        this.refreshTtl = Duration.ofDays(properties.jwt().refreshTtlDays());
    }

    public void addAuthCookies(HttpServletResponse response, String accessToken, String refreshToken) {
        response.addHeader(HttpHeaders.SET_COOKIE, buildAccessCookie(accessToken, accessTtl).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, buildRefreshCookie(refreshToken, refreshTtl).toString());
    }

    public void clearAuthCookies(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, buildAccessCookie("", Duration.ZERO).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, buildRefreshCookie("", Duration.ZERO).toString());
    }

    public Optional<String> readAccessToken(HttpServletRequest request) {
        return readCookie(request, cookieProps.accessName());
    }

    public Optional<String> readRefreshToken(HttpServletRequest request) {
        return readCookie(request, cookieProps.refreshName());
    }

    public ResponseCookie buildAccessCookie(String value, Duration maxAge) {
        return ResponseCookie.from(cookieProps.accessName(), value)
                .httpOnly(true)
                .secure(cookieProps.secure())
                .sameSite(cookieProps.sameSite())
                .path("/")
                .maxAge(maxAge)
                .build();
    }

    public ResponseCookie buildRefreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(cookieProps.refreshName(), value)
                .httpOnly(true)
                .secure(cookieProps.secure())
                .sameSite(cookieProps.sameSite())
                .path(cookieProps.refreshPath())
                .maxAge(maxAge)
                .build();
    }

    private static Optional<String> readCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return Optional.of(cookie.getValue());
            }
        }
        return Optional.empty();
    }
}
