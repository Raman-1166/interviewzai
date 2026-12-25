package com.hrroundtrainer.web;

import com.hrroundtrainer.config.AppProperties;
import com.hrroundtrainer.dto.request.LoginRequest;
import com.hrroundtrainer.dto.request.RegisterRequest;
import com.hrroundtrainer.dto.response.UserResponse;
import com.hrroundtrainer.exception.ErrorResponse;
import com.hrroundtrainer.security.JwtCookieFilter;
import com.hrroundtrainer.security.JwtService;
import com.hrroundtrainer.security.UserPrincipal;
import com.hrroundtrainer.service.AuthService;
import com.hrroundtrainer.service.AuthSession;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Register, login, logout and the current user.")
public class AuthController {

    private final AuthService authService;
    private final JwtService jwtService;
    private final AppProperties properties;

    public AuthController(AuthService authService, JwtService jwtService, AppProperties properties) {
        this.authService = authService;
        this.jwtService = jwtService;
        this.properties = properties;
    }

    @PostMapping("/register")
    @Operation(summary = "Create an account and sign in",
            description = "Creates the account, then sets the JWT cookie and the XSRF-TOKEN cookie.")
    @ApiResponse(responseCode = "201", description = "Account created")
    @ApiResponse(responseCode = "400", description = "Invalid input",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Email already in use",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthSession session = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, sessionCookie(session.token()).toString())
                .body(session.user());
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in", description = "Sets the JWT cookie and the XSRF-TOKEN cookie on success.")
    @ApiResponse(responseCode = "200", description = "Signed in")
    @ApiResponse(responseCode = "401", description = "Wrong email or password",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<UserResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthSession session = authService.login(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, sessionCookie(session.token()).toString())
                .body(session.user());
    }

    @PostMapping("/logout")
    @SecurityRequirement(name = "jwtCookie")
    @Operation(summary = "Sign out",
            description = "Invalidates all tokens of the user and clears the JWT cookie. Needs the X-XSRF-TOKEN header.")
    @ApiResponse(responseCode = "204", description = "Signed out")
    @ApiResponse(responseCode = "401", description = "Not authenticated")
    @ApiResponse(responseCode = "403", description = "Missing or wrong CSRF token")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal UserPrincipal principal) {
        authService.logout(principal.id());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, clearedSessionCookie().toString())
                .build();
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "jwtCookie")
    @Operation(summary = "Get the signed-in user")
    @ApiResponse(responseCode = "200", description = "Current user")
    @ApiResponse(responseCode = "401", description = "Not authenticated")
    public UserResponse me(@AuthenticationPrincipal UserPrincipal principal) {
        return authService.getCurrentUser(principal.id());
    }

    @GetMapping("/csrf")
    @Operation(summary = "Get a CSRF token",
            description = "Writes the XSRF-TOKEN cookie. Every response also carries a fresh token when needed.")
    @ApiResponse(responseCode = "200", description = "CSRF cookie set")
    public ResponseEntity<Void> csrf() {
        return ResponseEntity.ok().build();
    }

    private ResponseCookie sessionCookie(String token) {
        return ResponseCookie.from(JwtCookieFilter.COOKIE_NAME, token)
                .httpOnly(true)
                .secure(properties.cookie().secure())
                .sameSite(properties.cookie().sameSite())
                .path("/")
                .maxAge(Duration.ofSeconds(jwtService.ttlSeconds()))
                .build();
    }

    private ResponseCookie clearedSessionCookie() {
        return ResponseCookie.from(JwtCookieFilter.COOKIE_NAME, "")
                .httpOnly(true)
                .secure(properties.cookie().secure())
                .sameSite(properties.cookie().sameSite())
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
    }
}
