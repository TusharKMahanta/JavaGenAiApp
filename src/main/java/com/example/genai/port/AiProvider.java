package com.example.genai.port;

import com.example.genai.model.Message;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * Provider-agnostic AI interface. All LLM interactions MUST go through this port.
 * No SDK-specific types appear in method signatures (Principle II).
 */
public interface AiProvider {

    /**
     * Send a user message with full conversation history and return the AI response.
     */
    String chat(String userMessage, List<Message> history);

    /**
     * Stream the AI response token-by-token for real-time display.
     */
    Flux<String> streamChat(String userMessage, List<Message> history);

    /**
     * Return true if the AI provider is reachable and can process requests.
     */
    boolean isHealthy();
}
