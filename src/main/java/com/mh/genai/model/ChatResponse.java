package com.mh.genai.model;

import java.time.Instant;
import java.util.List;

public record ChatResponse(
        String response,
        String sessionId,
        Instant timestamp,
        boolean aiGenerated,
        List<SourceRef> sources
) {
    public ChatResponse {
        sources = sources == null ? List.of() : List.copyOf(sources);
    }

    public static ChatResponse of(String response, String sessionId) {
        return of(response, sessionId, List.of());
    }

    public static ChatResponse of(String response, String sessionId, List<SourceRef> sources) {
        return new ChatResponse(response, sessionId, Instant.now(), true, sources);
    }
}
