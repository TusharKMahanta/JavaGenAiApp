package com.mh.genai.service;

import com.mh.genai.model.HealthStatus;
import com.mh.genai.port.AiProvider;
import com.mh.genai.port.KnowledgeBase;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
public class HealthService {

    private static final Duration CACHE_TTL = Duration.ofSeconds(10);

    private final AiProvider aiProvider;
    private final KnowledgeBase knowledgeBase;
    private volatile HealthStatus cached;
    private volatile Instant lastChecked = Instant.EPOCH;

    public HealthService(AiProvider aiProvider, KnowledgeBase knowledgeBase) {
        this.aiProvider = aiProvider;
        this.knowledgeBase = knowledgeBase;
    }

    public HealthStatus getStatus() {
        if (cached == null || Duration.between(lastChecked, Instant.now()).compareTo(CACHE_TTL) > 0) {
            boolean healthy = aiProvider.isHealthy();
            cached = healthy ? HealthStatus.up(null) : HealthStatus.degraded(null);
            lastChecked = Instant.now();
        }
        // The provider check is cached; the knowledge-base status is not, because it changes during startup
        return cached.withKnowledgeBase(knowledgeBase.status());
    }
}
