package com.mh.genai.unit;

import com.mh.genai.model.HealthStatus;
import com.mh.genai.model.KnowledgeBaseStatus;
import com.mh.genai.port.AiProvider;
import com.mh.genai.port.KnowledgeBase;
import com.mh.genai.service.HealthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HealthServiceTest {

    private AiProvider aiProvider;
    private KnowledgeBase knowledgeBase;
    private HealthService healthService;

    @BeforeEach
    void setUp() {
        aiProvider = mock(AiProvider.class);
        knowledgeBase = mock(KnowledgeBase.class);
        when(knowledgeBase.status()).thenReturn(KnowledgeBaseStatus.completed(3, 1, 20));
        healthService = new HealthService(aiProvider, knowledgeBase);
    }

    @Test
    void getStatus_returnsUp_whenProviderIsHealthy() {
        when(aiProvider.isHealthy()).thenReturn(true);

        HealthStatus status = healthService.getStatus();

        assertThat(status.status()).isEqualTo("UP");
        assertThat(status.aiProvider()).isEqualTo("UP");
        assertThat(status.timestamp()).isNotNull();
    }

    @Test
    void getStatus_returnsDegraded_whenProviderIsUnhealthy() {
        when(aiProvider.isHealthy()).thenReturn(false);

        HealthStatus status = healthService.getStatus();

        assertThat(status.status()).isEqualTo("DEGRADED");
        assertThat(status.aiProvider()).isEqualTo("DOWN");
    }

    // ---- US4: knowledge-base status ----

    @Test
    void getStatus_includesKnowledgeBaseStatus() {
        when(aiProvider.isHealthy()).thenReturn(true);

        HealthStatus status = healthService.getStatus();

        assertThat(status.knowledgeBase().state()).isEqualTo(KnowledgeBaseStatus.State.READY);
        assertThat(status.knowledgeBase().documentsLoaded()).isEqualTo(3);
        assertThat(status.knowledgeBase().documentsRejected()).isEqualTo(1);
    }

    @Test
    void getStatus_staysUp_whenKnowledgeBaseEmptyOrFailed() {
        when(aiProvider.isHealthy()).thenReturn(true);
        when(knowledgeBase.status()).thenReturn(KnowledgeBaseStatus.failed());

        assertThat(healthService.getStatus().status()).isEqualTo("UP");

        when(knowledgeBase.status()).thenReturn(KnowledgeBaseStatus.completed(0, 0, 0));
        HealthStatus status = healthService.getStatus();
        assertThat(status.status()).isEqualTo("UP");
        assertThat(status.knowledgeBase().state()).isEqualTo(KnowledgeBaseStatus.State.EMPTY);
    }

    @Test
    void getStatus_reflectsKnowledgeBaseChanges_despiteProviderCache() {
        when(aiProvider.isHealthy()).thenReturn(true);
        when(knowledgeBase.status()).thenReturn(KnowledgeBaseStatus.loading());
        assertThat(healthService.getStatus().knowledgeBase().state()).isEqualTo(KnowledgeBaseStatus.State.LOADING);

        when(knowledgeBase.status()).thenReturn(KnowledgeBaseStatus.completed(1, 0, 3));
        assertThat(healthService.getStatus().knowledgeBase().state()).isEqualTo(KnowledgeBaseStatus.State.READY);
    }
}
