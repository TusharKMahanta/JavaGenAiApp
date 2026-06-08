package com.example.genai.service;

import com.example.genai.model.HealthStatus;
import com.example.genai.port.AiProvider;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
public class HealthService {

    private static final Duration CACHE_TTL = Duration.ofSeconds(10);

    private final AiProvider aiProvider;
    private volatile HealthStatus cached;
    private volatile Instant lastChecked = Instant.EPOCH;

    public HealthService(AiProvider aiProvider) {
        this.aiProvider = aiProvider;
    }

    public HealthStatus getStatus() {
        if (cached == null || Duration.between(lastChecked, Instant.now()).compareTo(CACHE_TTL) > 0) {
            boolean healthy = aiProvider.isHealthy();
            cached = healthy ? HealthStatus.up() : HealthStatus.degraded();
            lastChecked = Instant.now();
        }
        return cached;
    }
}
