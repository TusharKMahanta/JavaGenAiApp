package com.example.genai.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(
        @NotBlank(message = "must not be blank")
        @Size(max = 4000, message = "must not exceed 4000 characters")
        String message,

        @NotBlank(message = "must not be blank")
        String sessionId
) {
}
