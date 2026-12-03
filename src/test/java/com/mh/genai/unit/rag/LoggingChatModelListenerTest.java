package com.mh.genai.unit.rag;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.mh.genai.adapter.rag.LoggingChatModelListener;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.ModelProvider;
import dev.langchain4j.model.chat.listener.ChatModelErrorContext;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LoggingChatModelListenerTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger("ai.call");
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final LoggingChatModelListener listener = new LoggingChatModelListener();
    private final ChatRequest request = ChatRequest.builder().messages(UserMessage.from("secret prompt")).build();

    @BeforeEach
    void attach() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void detach() {
        logger.detachAppender(appender);
    }

    @Test
    void logsModelTokensLatencyAndCost_withoutPromptText() {
        Map<Object, Object> attrs = new HashMap<>();
        listener.onRequest(new ChatModelRequestContext(request, ModelProvider.OLLAMA, attrs));
        ChatResponse response = ChatResponse.builder().aiMessage(AiMessage.from("secret answer"))
                .modelName("qwen3.5").tokenUsage(new TokenUsage(120, 30)).build();

        listener.onResponse(new ChatModelResponseContext(response, request, ModelProvider.OLLAMA, attrs));

        String line = appender.list.get(0).getFormattedMessage();
        assertThat(line).matches("model=qwen3\\.5 inputTokens=120 outputTokens=30 latencyMs=\\d+ estimatedCostUsd=0\\.0");
        assertThat(line).doesNotContain("secret");
    }

    @Test
    void logsFailures() {
        Map<Object, Object> attrs = new HashMap<>();
        listener.onRequest(new ChatModelRequestContext(request, ModelProvider.OLLAMA, attrs));

        listener.onError(new ChatModelErrorContext(new IllegalStateException("x"), request, ModelProvider.OLLAMA, attrs));

        assertThat(appender.list.get(0).getFormattedMessage()).contains("model call failed").contains("IllegalStateException");
    }
}
