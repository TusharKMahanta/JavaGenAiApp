package com.mh.genai.model;

import java.time.Instant;

/**
 * Current state of the knowledge base, exposed through {@code /api/health}.
 */
public record KnowledgeBaseStatus(
        State state,
        int documentsLoaded,
        int documentsRejected,
        int passages,
        Instant loadedAt
) {

    public enum State {
        LOADING,
        READY,
        EMPTY,
        FAILED,
        DISABLED
    }

    public static KnowledgeBaseStatus loading() {
        return new KnowledgeBaseStatus(State.LOADING, 0, 0, 0, null);
    }

    public static KnowledgeBaseStatus disabled() {
        return new KnowledgeBaseStatus(State.DISABLED, 0, 0, 0, null);
    }

    public static KnowledgeBaseStatus failed() {
        return new KnowledgeBaseStatus(State.FAILED, 0, 0, 0, null);
    }

    public static KnowledgeBaseStatus completed(int loaded, int rejected, int passages) {
        State state = loaded > 0 ? State.READY : State.EMPTY;
        return new KnowledgeBaseStatus(state, loaded, rejected, passages, Instant.now());
    }
}
