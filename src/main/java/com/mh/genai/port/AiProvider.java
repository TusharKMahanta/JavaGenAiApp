package com.mh.genai.port;

import com.mh.genai.model.AiAnswer;
import com.mh.genai.model.ChatEvent;
import com.mh.genai.model.Message;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * Provider-agnostic AI interface. All LLM interactions MUST go through this port.
 * No SDK-specific types appear in method signatures (Principle II).
 */
public interface AiProvider {

    /**
     * Send a user message with full conversation history and return the AI answer,
     * including any knowledge-base sources it cites.
     */
    AiAnswer chat(String userMessage, List<Message> history);

    /**
     * Stream the AI answer: one or more {@link ChatEvent.Token} events, followed by at most one
     * {@link ChatEvent.Sources} event when the answer cites knowledge-base sources.
     */
    Flux<ChatEvent> streamChat(String userMessage, List<Message> history);

    /**
     * Return true if the AI provider is reachable and can process requests.
     */
    boolean isHealthy();
}
