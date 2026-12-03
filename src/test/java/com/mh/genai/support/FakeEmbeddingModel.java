package com.mh.genai.support;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Deterministic bag-of-words embedding model for tests: no Ollama required.
 * Words are hashed into a fixed number of buckets and the vector is L2-normalised, so texts sharing
 * words get a high cosine similarity.
 */
public class FakeEmbeddingModel implements EmbeddingModel {

    private static final int DIMENSIONS = 256;

    private final AtomicInteger calls = new AtomicInteger();
    private volatile RuntimeException failure;

    @Override
    public Response<List<Embedding>> embedAll(List<TextSegment> segments) {
        calls.incrementAndGet();
        if (failure != null) {
            throw failure;
        }
        return Response.from(segments.stream().map(s -> embedText(s.text())).toList());
    }

    @Override
    public int dimension() {
        return DIMENSIONS;
    }

    /** Makes every subsequent call throw the given exception (simulates Ollama being unreachable). */
    public void failWith(RuntimeException e) {
        this.failure = e;
    }

    public int calls() {
        return calls.get();
    }

    static Embedding embedText(String text) {
        float[] v = new float[DIMENSIONS];
        for (String token : text.toLowerCase(Locale.ROOT).split("\\W+")) {
            if (token.isBlank() || token.equals("search_document") || token.equals("search_query")) {
                continue;
            }
            v[Math.floorMod(token.hashCode(), DIMENSIONS)] += 1f;
        }
        double norm = 0;
        for (float f : v) {
            norm += f * f;
        }
        norm = Math.sqrt(norm);
        if (norm > 0) {
            for (int i = 0; i < v.length; i++) {
                v[i] = (float) (v[i] / norm);
            }
        }
        return Embedding.from(v);
    }
}
