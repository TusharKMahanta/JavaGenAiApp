package com.example.genai.integration;

import com.example.genai.model.ChatHistoryResponse;
import com.example.genai.model.ChatRequest;
import com.example.genai.model.ChatResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.wiremock.spring.ConfigureWireMock;
import org.wiremock.spring.EnableWireMock;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@EnableWireMock({
    @ConfigureWireMock(
        name = "openai",
        baseUrlProperties = "spring.ai.openai.base-url",
        filesUnderClasspath = "wiremock"
    )
})
class ChatApiIntegrationTest {

    @Autowired
    private TestRestTemplate rest;

    // ---- US1: Conversational Chat ----

    @Test
    void postMessage_returns200_withAiGeneratedTrue() {
        ChatRequest req = new ChatRequest("Hello AI", "it-session-1");

        ResponseEntity<ChatResponse> resp = rest.postForEntity("/api/chat/message", req, ChatResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().aiGenerated()).isTrue();
        assertThat(resp.getBody().response()).isNotBlank();
        assertThat(resp.getBody().sessionId()).isEqualTo("it-session-1");
    }

    @Test
    void postMessage_returns400_whenMessageIsBlank() {
        ChatRequest req = new ChatRequest("", "it-session-1");

        ResponseEntity<String> resp = rest.postForEntity("/api/chat/message", req, String.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void postMessage_returns400_whenSessionIdIsBlank() {
        ChatRequest req = new ChatRequest("Hello", "");

        ResponseEntity<String> resp = rest.postForEntity("/api/chat/message", req, String.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // ---- US2: History & Session Reset ----

    @Test
    void getHistory_returns200_withOrderedMessages() {
        String sessionId = "it-session-history";
        rest.postForEntity("/api/chat/message", new ChatRequest("First", sessionId), ChatResponse.class);
        rest.postForEntity("/api/chat/message", new ChatRequest("Second", sessionId), ChatResponse.class);

        ResponseEntity<ChatHistoryResponse> resp =
                rest.getForEntity("/api/chat/history/" + sessionId, ChatHistoryResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().messages()).hasSize(4); // 2 user + 2 AI
        assertThat(resp.getBody().messages().get(0).role()).isEqualTo("USER");
        assertThat(resp.getBody().messages().get(1).role()).isEqualTo("AI");
    }

    @Test
    void getHistory_returns404_forUnknownSession() {
        ResponseEntity<String> resp = rest.getForEntity("/api/chat/history/nonexistent-xyz", String.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void deleteSession_returns204_andClearsHistory() {
        String sessionId = "it-session-reset";
        rest.postForEntity("/api/chat/message", new ChatRequest("Hello", sessionId), ChatResponse.class);

        rest.delete("/api/chat/session/" + sessionId);

        ResponseEntity<ChatHistoryResponse> history =
                rest.getForEntity("/api/chat/history/" + sessionId, ChatHistoryResponse.class);
        assertThat(history.getBody()).isNotNull();
        assertThat(history.getBody().messages()).isEmpty();
    }

    // ---- US3: Health ----

    @Test
    void getHealth_returns200_withUpStatus() {
        ResponseEntity<String> resp = rest.getForEntity("/api/health", String.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).contains("\"status\"");
        assertThat(resp.getBody()).contains("\"aiProvider\"");
    }
}
