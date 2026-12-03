package com.mh.genai.adapter.rag;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;

/**
 * Knowledge-base settings ({@code rag.*}).
 */
@ConfigurationProperties("rag")
public record RagProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("./knowledge-base") Path documentsPath,
        @DefaultValue("20MB") DataSize maxFileSize,
        @DefaultValue("1000") int chunkSizeChars,
        @DefaultValue("150") int chunkOverlapChars,
        @DefaultValue("4") int topK,
        // Relevance score = (cosine + 1) / 2, so 0.7 means cosine >= 0.4. Tune with RagEvalSmokeTest.
        @DefaultValue("0.7") double minScore
) {

    /** Defaults, for tests and manual wiring. */
    public static RagProperties defaults(Path documentsPath) {
        return new RagProperties(true, documentsPath, DataSize.ofMegabytes(20), 1000, 150, 4, 0.7);
    }
}
