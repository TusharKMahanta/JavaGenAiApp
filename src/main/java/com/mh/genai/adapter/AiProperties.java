package com.mh.genai.adapter;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * AI provider settings ({@code ai.*}).
 */
@ConfigurationProperties("ai")
public record AiProperties(
        @DefaultValue Chat chat,
        @DefaultValue Ollama ollama
) {

    public static final String LOCAL_PROVIDER = "ollama";

    public record Chat(@DefaultValue(LOCAL_PROVIDER) String provider) {
    }

    public record Ollama(
            @DefaultValue("http://localhost:11434") String baseUrl,
            @DefaultValue("qwen3.5") String chatModel,
            @DefaultValue("nomic-embed-text") String embeddingModel
    ) {
    }

    /** True when the configured chat provider runs locally, so document content never leaves the machine. */
    public boolean isLocalProvider() {
        return LOCAL_PROVIDER.equalsIgnoreCase(chat.provider());
    }
}
