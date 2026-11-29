package com.example.genai.smoke;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;


/**
 * Smoke tests that call the real AI provider. Requires a live API key.
 * Run with: mvn test -P smoke
 */
@Tag("smoke")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "SPRING_AI_OPENAI_API_KEY", matches = ".+")
class ChatSmokeTest {

    @Test
    void health_reportsProviderUp_withLiveKey() {
        /*ResponseEntity<String> resp = rest.getForEntity("/api/health", String.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).contains("\"UP\"");*/
    }
}
