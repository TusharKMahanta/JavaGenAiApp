package com.mh.genai.unit;

import com.mh.genai.exception.AiProviderUnavailableException;
import com.mh.genai.model.AiAnswer;
import com.mh.genai.model.ChatEvent;
import com.mh.genai.model.ChatRequest;
import com.mh.genai.model.ChatResponse;
import com.mh.genai.model.SourceRef;
import com.mh.genai.port.AiProvider;
import com.mh.genai.service.ChatService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChatServiceTest {

    private AiProvider aiProvider;
    private ChatService chatService;

    @BeforeEach
    void setUp() {
        aiProvider = mock(AiProvider.class);
        chatService = new ChatService(aiProvider);
    }

    @Test
    void sendMessage_returnsAiResponse_andSetsAiGeneratedTrue() {
        when(aiProvider.chat(anyString(), any())).thenReturn(AiAnswer.of("Hello from AI"));

        ChatRequest req = new ChatRequest("Hello", "session-1");
        ChatResponse response = chatService.sendMessage(req);

        assertThat(response.response()).isEqualTo("Hello from AI");
        assertThat(response.sessionId()).isEqualTo("session-1");
        assertThat(response.aiGenerated()).isTrue();
        assertThat(response.timestamp()).isNotNull();
    }

    @Test
    void sendMessage_throwsIllegalArgument_whenMessageIsBlank() {
        ChatRequest req = new ChatRequest("  ", "session-1");

        assertThatThrownBy(() -> chatService.sendMessage(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("blank");
    }

    @Test
    void sendMessage_propagatesException_whenProviderFails() {
        when(aiProvider.chat(anyString(), any()))
                .thenThrow(new AiProviderUnavailableException("down", new RuntimeException()));

        ChatRequest req = new ChatRequest("Hello", "session-2");

        assertThatThrownBy(() -> chatService.sendMessage(req))
                .isInstanceOf(AiProviderUnavailableException.class);
    }

    @Test
    void sendMessage_maintainsConversationHistory_acrossMultipleTurns() {
        when(aiProvider.chat(anyString(), any())).thenReturn(AiAnswer.of("AI reply"));

        chatService.sendMessage(new ChatRequest("Turn 1", "session-3"));
        chatService.sendMessage(new ChatRequest("Turn 2", "session-3"));

        // After two exchanges, history should have 4 messages (2 user + 2 AI)
        var history = chatService.getHistory("session-3");
        assertThat(history.messages()).hasSize(4);
    }

    @Test
    void streamMessage_returnsFlux_whenMessageIsValid() {
        when(aiProvider.streamChat(anyString(), any())).thenReturn(Flux.just(new ChatEvent.Token("Hello"), new ChatEvent.Token(" world")));

        var flux = chatService.streamMessage("session-4", "Hi");

        assertThat(flux).isNotNull();
        var tokens = flux.collectList().block();
        assertThat(tokens).containsExactly(new ChatEvent.Token("Hello"), new ChatEvent.Token(" world"));
    }

    @Test
    void streamMessage_recordsUserAndAiTurns_inHistory() {
        when(aiProvider.streamChat(anyString(), any())).thenReturn(Flux.just(new ChatEvent.Token("Hello"), new ChatEvent.Token(" world")));

        chatService.streamMessage("session-6", "Hi").blockLast();

        var messages = chatService.getHistory("session-6").messages();
        assertThat(messages).hasSize(2);
        assertThat(messages.get(0).role()).isEqualTo("USER");
        assertThat(messages.get(0).content()).isEqualTo("Hi");
        assertThat(messages.get(1).role()).isEqualTo("AI");
        assertThat(messages.get(1).content()).isEqualTo("Hello world");
    }

    @Test
    void streamMessage_returnsError_whenMessageIsBlank() {
        var flux = chatService.streamMessage("session-4", "   ");

        assertThatThrownBy(() -> flux.collectList().block())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resetSession_clearsHistory() {
        when(aiProvider.chat(anyString(), any())).thenReturn(AiAnswer.of("AI reply"));
        chatService.sendMessage(new ChatRequest("Hello", "session-5"));

        chatService.resetSession("session-5");

        var history = chatService.getHistory("session-5");
        assertThat(history.messages()).isEmpty();
    }

    // ---- FR-018: retrieved context counts toward the token budget ----

    @Test
    void sendMessage_countsRetrievedContextTokens() {
        when(aiProvider.chat(anyString(), any())).thenReturn(new AiAnswer("abcd", List.of(), 500));

        chatService.sendMessage(new ChatRequest("abcd", "session-7"));

        assertThat(chatService.tokensUsed()).isEqualTo(1 + 1 + 500);
    }

    @Test
    void sendMessage_returnsSources() {
        var src = new SourceRef("warranty.pdf", 2, null);
        when(aiProvider.chat(anyString(), any())).thenReturn(new AiAnswer("30 months", List.of(src), 10));

        ChatResponse response = chatService.sendMessage(new ChatRequest("X200?", "session-8"));

        assertThat(response.sources()).containsExactly(src);
    }

    @Test
    void streamMessage_passesSourcesThrough_andCountsContext_butKeepsOnlyTextInHistory() {
        var sources = new ChatEvent.Sources(List.of(new SourceRef("a.md", null, "S")), 300);
        when(aiProvider.streamChat(anyString(), any())).thenReturn(Flux.just(new ChatEvent.Token("abcd"), sources));

        var events = chatService.streamMessage("session-9", "abcd").collectList().block();

        assertThat(events).containsExactly(new ChatEvent.Token("abcd"), sources);
        assertThat(chatService.tokensUsed()).isEqualTo(300 + 1 + 1);
        assertThat(chatService.getHistory("session-9").messages().get(1).content()).isEqualTo("abcd");
    }
}
