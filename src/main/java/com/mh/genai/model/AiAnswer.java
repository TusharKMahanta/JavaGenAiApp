package com.mh.genai.model;

import java.util.List;

/**
 * Result of one assistant turn.
 *
 * @param text                  the answer text
 * @param sources               knowledge-base sources the answer cites; empty when the knowledge base was not used
 * @param contextTokensEstimate estimated tokens of retrieved knowledge-base context added to the prompt
 */
public record AiAnswer(String text, List<SourceRef> sources, long contextTokensEstimate) {

    public AiAnswer {
        sources = sources == null ? List.of() : List.copyOf(sources);
        if (contextTokensEstimate < 0) {
            throw new IllegalArgumentException("contextTokensEstimate must be >= 0");
        }
    }

    public static AiAnswer of(String text) {
        return new AiAnswer(text, List.of(), 0);
    }
}
