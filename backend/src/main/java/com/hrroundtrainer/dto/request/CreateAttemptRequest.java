package com.hrroundtrainer.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateAttemptRequest(
        @Schema(example = "1", description = "Id of the question being answered")
        @NotNull(message = "Question id is required.")
        @Positive(message = "Question id must be a positive number.")
        Long questionId,

        @Schema(example = "I studied computer science and I have worked on three backend projects. I like to build APIs and test them well.")
        @NotBlank(message = "Answer is required.")
        @Size(min = 20, max = 5000, message = "Answer must be 20 to 5000 characters.")
        String answer
) {
}
