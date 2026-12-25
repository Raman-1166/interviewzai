package com.interviewcoach.auth.dto;

import com.interviewcoach.auth.domain.ConsentType;
import com.interviewcoach.auth.domain.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 10, max = 128) String password,
            @NotBlank @Size(min = 2, max = 100) String displayName
    ) {
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(max = 128) String password
    ) {
    }

    public record VerifyEmailRequest(
            @NotBlank @Size(min = 20, max = 200) String token
    ) {
    }

    public record ForgotPasswordRequest(
            @NotBlank @Email @Size(max = 255) String email
    ) {
    }

    public record ResetPasswordRequest(
            @NotBlank @Size(min = 20, max = 200) String token,
            @NotBlank @Size(min = 10, max = 128) String newPassword
    ) {
    }

    public record UserDto(
            UUID id,
            String email,
            String displayName,
            UserRole role,
            boolean emailVerified,
            Instant createdAt
    ) {
    }

    public record ConsentItemRequest(
            @NotNull ConsentType consentType,
            @NotBlank @Size(max = 20) String consentVersion,
            boolean granted
    ) {
    }

    public record UpdateConsentsRequest(
            @NotEmpty @Valid List<ConsentItemRequest> consents
    ) {
    }

    public record ConsentStatusDto(
            ConsentType consentType,
            String consentVersion,
            boolean granted,
            Instant grantedAt,
            Instant revokedAt
    ) {
    }

    public record DeleteAccountRequest(
            @NotBlank @Size(max = 128) String password,
            @NotBlank String confirmationText
    ) {
    }
}
