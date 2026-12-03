package com.mh.genai.support;

import com.mh.genai.adapter.AiProperties;
import com.mh.genai.adapter.rag.KnowledgeBaseIndex;

import java.lang.reflect.Method;

/** Shared helpers for knowledge-base tests. */
public final class RagTestSupport {

    private RagTestSupport() {
    }

    public static AiProperties ai(String provider) {
        return new AiProperties(new AiProperties.Chat(provider),
                new AiProperties.Ollama("http://localhost:11434", "qwen3.5", "nomic-embed-text"));
    }

    /** Runs the package-private ingest() synchronously, as the background thread would. */
    public static void ingest(KnowledgeBaseIndex index) {
        try {
            Method m = KnowledgeBaseIndex.class.getDeclaredMethod("ingest");
            m.setAccessible(true);
            m.invoke(index);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
