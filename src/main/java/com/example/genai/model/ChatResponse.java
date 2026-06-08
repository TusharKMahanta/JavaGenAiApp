package com.example.genai.model;

import java.time.Instant;

public record ChatResponse(
        String response,
        String sessionId,
        Instant timestamp,
        boolean aiGenerated
) {
    public static ChatResponse of(String response, String sessionId) {
        return new ChatResponse(response, sessionId, Instant.now(), true);
    }
}
