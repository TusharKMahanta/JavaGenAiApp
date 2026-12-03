package com.mh.genai.adapter.rag;

import com.mh.genai.adapter.AiProperties;
import com.mh.genai.model.KnowledgeBaseStatus;
import com.mh.genai.port.KnowledgeBase;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The knowledge base: loads the documents folder in the background after startup, embeds the passages
 * into an in-memory store, and answers similarity searches. The document set is fixed for the lifetime
 * of the process (FR-015); a restart rebuilds it.
 */
public class KnowledgeBaseIndex implements KnowledgeBase {

    private static final Logger LOG = LoggerFactory.getLogger("ai.rag");
    private static final int EMBED_BATCH_SIZE = 32;

    private final RagProperties rag;
    private final DocumentLoader loader;
    private final PrefixedEmbeddingModel embeddings;
    private final EmbeddingStore<TextSegment> store;
    private final String disabledReason;

    private volatile KnowledgeBaseStatus status;

    public KnowledgeBaseIndex(RagProperties rag, AiProperties ai, DocumentLoader loader,
                              PrefixedEmbeddingModel embeddings, EmbeddingStore<TextSegment> store) {
        this.rag = rag;
        this.loader = loader;
        this.embeddings = embeddings;
        this.store = store;
        this.disabledReason = disabledReason(rag, ai);
        this.status = disabledReason == null ? KnowledgeBaseStatus.loading() : KnowledgeBaseStatus.disabled();
    }

    /** Local-only guard (FR-016): documents are never sent to a non-local provider. */
    private static String disabledReason(RagProperties rag, AiProperties ai) {
        if (!rag.enabled()) {
            return "rag.enabled=false";
        }
        if (!ai.isLocalProvider()) {
            return "non-local provider '" + ai.chat().provider() + "'";
        }
        return null;
    }

    @Override
    public KnowledgeBaseStatus status() {
        return status;
    }

    public boolean isDisabled() {
        return status.state() == KnowledgeBaseStatus.State.DISABLED;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        if (isDisabled()) {
            LOG.warn("kb.disabled reason={}", disabledReason);
            return;
        }
        Thread.ofVirtual().name("kb-ingest").start(this::ingest);
    }

    /** Loads, splits, embeds and stores every document. Package-visible so tests can run it synchronously. */
    void ingest() {
        if (isDisabled()) {
            return;
        }
        long start = System.currentTimeMillis();
        try {
            DocumentLoader.LoadResult result = loader.load(rag.documentsPath());
            List<TextSegment> segments = split(result.documents());
            embedAndStore(segments);
            List<KnowledgeDocument> records = withPassageCounts(result.records(), segments);
            logSummary(records, segments.size(), System.currentTimeMillis() - start);
            int loaded = (int) records.stream().filter(KnowledgeDocument::isLoaded).count();
            status = KnowledgeBaseStatus.completed(loaded, records.size() - loaded, segments.size());
        } catch (RuntimeException e) {
            LOG.error("kb.failed elapsedMs={} error={}", System.currentTimeMillis() - start, e.toString());
            status = KnowledgeBaseStatus.failed();
        }
    }

    /** Passages relevant to {@code query}, best first, at most {@code rag.top-k}, each scoring at least {@code rag.min-score}. */
    public List<EmbeddingMatch<TextSegment>> search(String query) {
        EmbeddingSearchRequest request = EmbeddingSearchRequest.builder()
                .queryEmbedding(embeddings.embedQuery(query))
                .maxResults(rag.topK())
                .minScore(rag.minScore())
                .build();
        return store.search(request).matches();
    }

    private List<TextSegment> split(List<Document> documents) {
        DocumentSplitter splitter = DocumentSplitters.recursive(rag.chunkSizeChars(), rag.chunkOverlapChars());
        List<TextSegment> segments = new ArrayList<>();
        for (Document document : documents) {
            segments.addAll(splitter.split(document));
        }
        return segments;
    }

    private void embedAndStore(List<TextSegment> segments) {
        for (int i = 0; i < segments.size(); i += EMBED_BATCH_SIZE) {
            List<TextSegment> batch = segments.subList(i, Math.min(i + EMBED_BATCH_SIZE, segments.size()));
            List<Embedding> vectors = embeddings.embedDocuments(batch);
            store.addAll(vectors, batch);
        }
    }

    private static List<KnowledgeDocument> withPassageCounts(List<KnowledgeDocument> records,
                                                             List<TextSegment> segments) {
        Map<String, Long> counts = segments.stream().collect(Collectors.groupingBy(
                s -> s.metadata().getString(DocumentLoader.SOURCE), Collectors.counting()));
        return records.stream()
                .map(r -> r.isLoaded() ? r.withPassages(counts.getOrDefault(r.path(), 0L).intValue()) : r)
                .toList();
    }

    /** Startup summary (FR-014). Never logs document text (FR-017). */
    private static void logSummary(List<KnowledgeDocument> records, int passages, long elapsedMs) {
        for (KnowledgeDocument r : records) {
            if (r.isLoaded()) {
                LOG.info("kb.ingest LOADED {} passages={}", r.path(), r.passages());
            } else {
                LOG.warn("kb.ingest REJECTED {} reason={}", r.path(), r.rejectionReason());
            }
        }
        long loaded = records.stream().filter(KnowledgeDocument::isLoaded).count();
        LOG.info("kb.ready documentsLoaded={} documentsRejected={} passages={} elapsedMs={}",
                loaded, records.size() - loaded, passages, elapsedMs);
    }
}
