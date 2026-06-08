package com.example.genai.unit;

import com.example.genai.model.HealthStatus;
import com.example.genai.port.AiProvider;
import com.example.genai.service.HealthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HealthServiceTest {

    private AiProvider aiProvider;
    private HealthService healthService;

    @BeforeEach
    void setUp() {
        aiProvider = mock(AiProvider.class);
        healthService = new HealthService(aiProvider);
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
}
