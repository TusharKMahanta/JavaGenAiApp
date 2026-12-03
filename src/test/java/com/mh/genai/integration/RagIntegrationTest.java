package com.mh.genai.integration;

import com.mh.genai.model.KnowledgeBaseStatus;
import com.mh.genai.port.KnowledgeBase;
import com.mh.genai.support.FakeEmbeddingModel;
import com.mh.genai.support.RagFixtures;
import com.mh.genai.support.ScriptedChatModel;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end: documents folder → background ingestion → agent tool call → REST / SSE response with sources.
 * Uses a fake embedding model and a scripted LLM, so no Ollama is needed (Constitution V).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class RagIntegrationTest {

    private static final String X200_ANSWER = "The X200 warranty is 30 months [source: warranty.pdf p.2].";

    @TestConfiguration
    static class StubModels {
        @Bean
        @Primary
        EmbeddingModel fakeEmbeddingModel() {
            return new FakeEmbeddingModel();
        }

        @Bean
        @Primary
        ScriptedChatModel scriptedChatModel() {
            return ScriptedChatModel.answering("unscripted");
        }
    }

    @DynamicPropertySource
    static void documents(DynamicPropertyRegistry registry) throws IOException {
        Path docs = Files.createTempDirectory("rag-it-");
        RagFixtures.standardSet(docs);
        registry.add("rag.documents-path", docs::toString);
    }

    @LocalServerPort
    int port;

    @Autowired
    ScriptedChatModel model;

    @Autowired
    ChatModel chatModel;

    @Autowired
    KnowledgeBase knowledgeBase;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @BeforeEach
    void waitForKnowledgeBase() throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5_000;
        while (knowledgeBase.status().state() == KnowledgeBaseStatus.State.LOADING
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertThat(knowledgeBase.status().state()).isEqualTo(KnowledgeBaseStatus.State.READY);
    }

    private HttpResponse<String> postMessage(String message) throws Exception {
        String body = "{\"message\":\"" + message + "\",\"sessionId\":\"" + UUID.randomUUID() + "\"}";
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/chat/message"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private String stream(String message) throws Exception {
        String url = "http://localhost:" + port + "/api/chat/stream?sessionId=" + UUID.randomUUID()
                + "&message=" + URLEncoder.encode(message, StandardCharsets.UTF_8);
        return http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).GET().build(),
                HttpResponse.BodyHandlers.ofString()).body();
    }

    // ---- US1 ----

    @Test
    void agentUsesTheScriptedModel() {
        assertThat(chatModel).isSameAs(model);
    }

    @Test
    void postMessage_returnsGroundedAnswer_fromIngestedDocuments() throws Exception {
        model.setScript(ScriptedChatModel.searchingThenAnswering("X200 warranty period", X200_ANSWER));

        HttpResponse<String> resp = postMessage("How long is the X200 warranty?");

        assertThat(resp.statusCode()).isEqualTo(200);
        assertThat(resp.body()).contains(X200_ANSWER.replace("\"", "\\\"")).contains("\"aiGenerated\":true");
        assertThat(model.lastToolResult()).contains("source=\"warranty.pdf\" page=\"2\"").contains(RagFixtures.X200_FACT);
    }

    // ---- US2 ----

    @Test
    void postMessage_includesCitedSources() throws Exception {
        model.setScript(ScriptedChatModel.searchingThenAnswering("X200 warranty period", X200_ANSWER));

        String body = postMessage("How long is the X200 warranty?").body();

        assertThat(body).contains("\"sources\":[{\"document\":\"warranty.pdf\",\"page\":2,\"section\":null}]");
    }

    @Test
    void generalQuestion_hasEmptySources() throws Exception {
        model.setScript(ScriptedChatModel.answering("12 × 7 = 84"));

        String body = postMessage("What is 12 times 7?").body();

        assertThat(body).contains("\"sources\":[]");
        assertThat(model.lastToolResult()).isNull();
    }

    @Test
    void stream_emitsSourcesEventBeforeDone() throws Exception {
        model.setScript(ScriptedChatModel.searchingThenAnswering("X200 warranty period", X200_ANSWER));

        String sse = stream("How long is the X200 warranty?");

        assertThat(sse).contains("event:token").contains("event:sources").contains("event:done");
        assertThat(sse.indexOf("event:token")).isLessThan(sse.indexOf("event:sources"));
        assertThat(sse.indexOf("event:sources")).isLessThan(sse.indexOf("event:done"));
        assertThat(sse).contains("[{\"document\":\"warranty.pdf\",\"page\":2,\"section\":null}]");
    }

    @Test
    void stream_generalQuestion_hasNoSourcesEvent() throws Exception {
        model.setScript(ScriptedChatModel.answering("Hello!"));

        String sse = stream("Hi there");

        assertThat(sse).contains("event:token").contains("event:done").doesNotContain("event:sources");
    }

    // ---- US3 ----

    @Test
    void unanswerableQuestion_saysNotFound_withNoSources() throws Exception {
        model.setScript(ScriptedChatModel.searchingThenAnswering("X900 warranty",
                "I couldn't find information about the X900 in the knowledge base."));

        String body = postMessage("What is the X900 warranty?").body();

        assertThat(model.lastToolResult()).isEqualTo("No relevant passages were found in the knowledge base.");
        assertThat(body).contains("couldn't find").contains("\"sources\":[]");
    }

    // ---- US4 ----

    @Test
    void health_reportsKnowledgeBaseStatus() throws Exception {
        model.setScript(ScriptedChatModel.answering("OK"));

        String body = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/health"))
                .GET().build(), HttpResponse.BodyHandlers.ofString()).body();

        assertThat(body).contains("\"knowledgeBase\":{\"state\":\"READY\",\"documentsLoaded\":4,"
                + "\"documentsRejected\":0");
        assertThat(body).containsPattern("\"loadedAt\":\"\\d{4}-");
    }
}
