package com.mh.genai.model;

import java.time.Instant;

/**
 * Health of the app. The knowledge base is reported separately and never makes the overall status
 * DEGRADED: general chat still works while it is loading, empty or failed.
 */
public record HealthStatus(String status, String aiProvider, Instant timestamp, KnowledgeBaseStatus knowledgeBase) {

    public static HealthStatus up(KnowledgeBaseStatus knowledgeBase) {
        return new HealthStatus("UP", "UP", Instant.now(), knowledgeBase);
    }

    public static HealthStatus degraded(KnowledgeBaseStatus knowledgeBase) {
        return new HealthStatus("DEGRADED", "DOWN", Instant.now(), knowledgeBase);
    }

    public HealthStatus withKnowledgeBase(KnowledgeBaseStatus kb) {
        return new HealthStatus(status, aiProvider, timestamp, kb);
    }
}
