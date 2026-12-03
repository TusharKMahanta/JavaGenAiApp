package com.mh.genai.unit.rag;

import com.mh.genai.adapter.AiProperties;
import com.mh.genai.adapter.rag.DocumentLoader;
import com.mh.genai.adapter.rag.KnowledgeBaseIndex;
import com.mh.genai.adapter.rag.PrefixedEmbeddingModel;
import com.mh.genai.adapter.rag.RagProperties;
import com.mh.genai.model.KnowledgeBaseStatus.State;
import com.mh.genai.support.FakeEmbeddingModel;
import com.mh.genai.support.RagFixtures;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;

import static com.mh.genai.support.RagTestSupport.ai;
import static com.mh.genai.support.RagTestSupport.ingest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class KnowledgeBaseIndexTest {

    @TempDir
    Path dir;

    private final FakeEmbeddingModel embeddingModel = new FakeEmbeddingModel();

    private KnowledgeBaseIndex index(RagProperties rag, AiProperties ai, DocumentLoader loader) {
        return new KnowledgeBaseIndex(rag, ai, loader,
                new PrefixedEmbeddingModel(embeddingModel, true), new InMemoryEmbeddingStore<TextSegment>());
    }

    private KnowledgeBaseIndex index(Path docs) {
        return index(RagProperties.defaults(docs), ai("ollama"), new DocumentLoader(DataSize.ofMegabytes(20)));
    }

    // ---- US1 ----

    @Test
    void ingest_standardSet_becomesReady_withCounts() {
        RagFixtures.standardSet(dir);
        var index = index(dir);
        assertThat(index.status().state()).isEqualTo(State.LOADING);

        ingest(index);

        var status = index.status();
        assertThat(status.state()).isEqualTo(State.READY);
        assertThat(status.documentsLoaded()).isEqualTo(4);
        assertThat(status.documentsRejected()).isZero();
        assertThat(status.passages()).isGreaterThanOrEqualTo(6);
        assertThat(status.loadedAt()).isNotNull();
    }

    @Test
    void search_returnsMatchingPassage_withSourceAndPage() {
        RagFixtures.standardSet(dir);
        var index = index(dir);
        ingest(index);

        var matches = index.search("How long is the X200 warranty period?");

        assertThat(matches).isNotEmpty().hasSizeLessThanOrEqualTo(4);
        var top = matches.get(0).embedded().metadata();
        assertThat(top.getString("source")).isEqualTo("warranty.pdf");
        assertThat(top.getInteger("page")).isEqualTo(2);
    }

    // ---- US3 ----

    @Test
    void search_unrelatedQuery_returnsNothing_belowMinScore() {
        RagFixtures.standardSet(dir);
        var index = index(dir);
        ingest(index);

        assertThat(index.search("quantum chromodynamics lattice gauge")).isEmpty();
    }

    // ---- US4 ----

    @Test
    void ingest_missingFolder_isEmpty() {
        var index = index(dir.resolve("missing"));

        ingest(index);

        assertThat(index.status().state()).isEqualTo(State.EMPTY);
        assertThat(index.status().documentsLoaded()).isZero();
        assertThat(index.status().passages()).isZero();
    }

    @Test
    void ingest_onlyRejectedFiles_isEmpty_withRejectedCount() {
        RagFixtures.write(dir, "data.xlsx", new byte[]{1});
        RagFixtures.text(dir, "blank.txt", " ");
        var index = index(dir);

        ingest(index);

        assertThat(index.status().state()).isEqualTo(State.EMPTY);
        assertThat(index.status().documentsRejected()).isEqualTo(2);
    }

    @Test
    void ingest_embeddingFailure_isFailed() {
        RagFixtures.standardSet(dir);
        embeddingModel.failWith(new IllegalStateException("Ollama unreachable"));
        var index = index(dir);

        ingest(index);

        assertThat(index.status().state()).isEqualTo(State.FAILED);
    }

    // ---- FR-016: local-only guard ----

    @Test
    void nonLocalProvider_isDisabled_andNeverReadsDocuments() {
        DocumentLoader loader = mock(DocumentLoader.class);
        var index = index(RagProperties.defaults(dir), ai("anthropic"), loader);

        index.onApplicationReady();
        ingest(index);

        assertThat(index.status().state()).isEqualTo(State.DISABLED);
        assertThat(index.isDisabled()).isTrue();
        verifyNoInteractions(loader);
        assertThat(embeddingModel.calls()).isZero();
    }

    @Test
    void ragDisabledByConfig_isDisabled() {
        var rag = new RagProperties(false, dir, DataSize.ofMegabytes(20), 1000, 150, 4, 0.7);
        var index = index(rag, ai("ollama"), new DocumentLoader(DataSize.ofMegabytes(20)));

        assertThat(index.status().state()).isEqualTo(State.DISABLED);
    }
}
