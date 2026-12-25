package com.hrroundtrainer.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @Schema(example = "ana@example.com")
        @NotBlank(message = "Email is required.")
        @Email(message = "Email must be valid.")
        @Size(max = 255, message = "Email must be at most 255 characters.")
        String email,

        @Schema(example = "S3curePassw0rd!")
        @NotBlank(message = "Password is required.")
        @Size(min = 8, max = 72, message = "Password must be 8 to 72 characters.")
        String password,

        @Schema(example = "Ana")
        @NotBlank(message = "Display name is required.")
        @Size(max = 100, message = "Display name must be at most 100 characters.")
        String displayName
) {
}
