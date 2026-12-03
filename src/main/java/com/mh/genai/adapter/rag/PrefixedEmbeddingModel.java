package com.mh.genai.adapter.rag;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;

import java.util.List;

/**
 * Wraps the embedding model and adds the task prefixes that {@code nomic-embed-text} was trained with
 * ({@code search_document: } for passages, {@code search_query: } for questions), research R2.
 * Prefixes are skipped for models that don't use them.
 */
public class PrefixedEmbeddingModel {

    static final String DOCUMENT_PREFIX = "search_document: ";
    static final String QUERY_PREFIX = "search_query: ";

    private final EmbeddingModel delegate;
    private final boolean usePrefixes;

    public PrefixedEmbeddingModel(EmbeddingModel delegate, boolean usePrefixes) {
        this.delegate = delegate;
        this.usePrefixes = usePrefixes;
    }

    /** True for model names that expect nomic-style task prefixes. */
    public static boolean expectsPrefixes(String modelName) {
        return modelName != null && modelName.toLowerCase().contains("nomic");
    }

    public List<Embedding> embedDocuments(List<TextSegment> segments) {
        List<TextSegment> input = usePrefixes
                ? segments.stream().map(s -> TextSegment.from(DOCUMENT_PREFIX + s.text(), s.metadata())).toList()
                : segments;
        return delegate.embedAll(input).content();
    }

    public Embedding embedQuery(String query) {
        String input = usePrefixes ? QUERY_PREFIX + query : query;
        return delegate.embedAll(List.of(TextSegment.from(input))).content().get(0);
    }
}
