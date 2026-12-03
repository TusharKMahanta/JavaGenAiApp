package com.mh.genai.adapter.rag;

import com.mh.genai.adapter.AiProperties;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.ollama.OllamaEmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Knowledge-base wiring. All LangChain4j RAG types stay in this package (Principle II).
 * Tests replace {@link EmbeddingModel} with a {@code @Primary} fake.
 */
@Configuration
public class RagConfig {

    @Bean
    public EmbeddingModel ollamaEmbeddingModel(AiProperties ai) {
        return OllamaEmbeddingModel.builder()
                .baseUrl(ai.ollama().baseUrl())
                .modelName(ai.ollama().embeddingModel())
                .timeout(Duration.ofSeconds(60))
                .build();
    }

    @Bean
    public PrefixedEmbeddingModel prefixedEmbeddingModel(EmbeddingModel embeddingModel, AiProperties ai) {
        return new PrefixedEmbeddingModel(embeddingModel,
                PrefixedEmbeddingModel.expectsPrefixes(ai.ollama().embeddingModel()));
    }

    @Bean
    public EmbeddingStore<TextSegment> knowledgeBaseStore() {
        return new InMemoryEmbeddingStore<>();
    }

    @Bean
    public DocumentLoader documentLoader(RagProperties rag) {
        return new DocumentLoader(rag.maxFileSize());
    }

    @Bean
    public KnowledgeBaseIndex knowledgeBaseIndex(RagProperties rag, AiProperties ai, DocumentLoader loader,
                                                 PrefixedEmbeddingModel embeddings,
                                                 EmbeddingStore<TextSegment> store) {
        return new KnowledgeBaseIndex(rag, ai, loader, embeddings, store);
    }

    @Bean
    public KnowledgeBaseTool knowledgeBaseTool(KnowledgeBaseIndex index) {
        return new KnowledgeBaseTool(index);
    }
}
