package com.example.genai.model;

import java.time.Instant;

public record HealthStatus(String status, String aiProvider, Instant timestamp) {

    public static HealthStatus up() {
        return new HealthStatus("UP", "UP", Instant.now());
    }

    public static HealthStatus degraded() {
        return new HealthStatus("DEGRADED", "DOWN", Instant.now());
    }
}
