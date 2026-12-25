package com.interviewcoach.security;

import com.interviewcoach.auth.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtCookieAuthFilter extends OncePerRequestFilter {

    public static final String MDC_USER_ID = "userId";

    private final CookieService cookieService;
    private final JwtService jwtService;
    private final UserRepository userRepository;

    public JwtCookieAuthFilter(CookieService cookieService, JwtService jwtService, UserRepository userRepository) {
        this.cookieService = cookieService;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        boolean putUserId = false;
        try {
            if (SecurityContextHolder.getContext().getAuthentication() == null) {
                Optional<String> rawToken = cookieService.readAccessToken(request);
                if (rawToken.isPresent()) {
                    authenticateIfValid(rawToken.get(), request);
                    if (SecurityContextHolder.getContext().getAuthentication() != null
                            && SecurityContextHolder.getContext().getAuthentication().getPrincipal() instanceof UserPrincipal p) {
                        MDC.put(MDC_USER_ID, p.id().toString());
                        putUserId = true;
                    }
                }
            }
            filterChain.doFilter(request, response);
        } finally {
            if (putUserId) {
                MDC.remove(MDC_USER_ID);
            }
        }
    }

    private void authenticateIfValid(String token, HttpServletRequest request) {
        Optional<JwtService.ParsedAccessToken> parsed = jwtService.parseAccessToken(token);
        if (parsed.isEmpty()) {
            return;
        }
        JwtService.ParsedAccessToken claims = parsed.get();
        Optional<UserRepository.AuthState> stateOpt = userRepository.findAuthStateById(claims.userId());
        if (stateOpt.isEmpty()) {
            return;
        }
        UserRepository.AuthState state = stateOpt.get();
        if (state.tokenVersion() != claims.tokenVersion()) {
            return;
        }
        UserPrincipal principal = new UserPrincipal(
                state.id(),
                state.email(),
                state.displayName(),
                state.role(),
                state.emailVerified(),
                state.tokenVersion()
        );
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
