package com.mh.genai.adapter.rag;

import com.mh.genai.model.KnowledgeBaseStatus;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Locale;

/**
 * The agent's view of the knowledge base. Passages are returned inside {@code <retrieved_documents>}
 * with escaped text so a document can't break out of the block (research R8); the adapter parses the
 * same format back into citations (research R7).
 */
public class KnowledgeBaseTool {

    public static final String TOOL_NAME = "searchKnowledgeBase";

    static final String NO_RESULTS = "No relevant passages were found in the knowledge base.";
    static final String LOADING = "The knowledge base is still loading. Tell the user to try again shortly.";
    static final String UNAVAILABLE = "Knowledge base search is temporarily unavailable.";

    private static final Logger LOG = LoggerFactory.getLogger("ai.rag");

    private final KnowledgeBaseIndex index;

    public KnowledgeBaseTool(KnowledgeBaseIndex index) {
        this.index = index;
    }

    @Tool(name = TOOL_NAME, value = "Search the organisation's document knowledge base. Use this for any question "
            + "about the organisation's products, policies, procedures or other internal topics. Pass a "
            + "standalone search query that makes sense without the conversation history.")
    public String searchKnowledgeBase(@P("standalone search query") String query) {
        KnowledgeBaseStatus.State state = index.status().state();
        switch (state) {
            case LOADING:
                return LOADING;
            case FAILED:
                return UNAVAILABLE;
            case EMPTY:
            case DISABLED:
                return NO_RESULTS;
            default:
                break;
        }
        long start = System.currentTimeMillis();
        try {
            List<EmbeddingMatch<TextSegment>> matches = index.search(query == null ? "" : query);
            LOG.info("kb.search queryLen={} results={} topScore={} latencyMs={}",
                    query == null ? 0 : query.length(), matches.size(),
                    matches.isEmpty() ? "-" : formatScore(matches.get(0).score()),
                    System.currentTimeMillis() - start);
            return matches.isEmpty() ? NO_RESULTS : format(matches);
        } catch (RuntimeException e) {
            LOG.warn("kb.search failed error={}", e.getClass().getSimpleName());
            return UNAVAILABLE;
        }
    }

    static String format(List<EmbeddingMatch<TextSegment>> matches) {
        StringBuilder out = new StringBuilder("<retrieved_documents>\n");
        for (EmbeddingMatch<TextSegment> match : matches) {
            TextSegment segment = match.embedded();
            Metadata md = segment.metadata();
            out.append("<passage source=\"").append(escape(md.getString(DocumentLoader.SOURCE))).append('"');
            Integer page = md.getInteger(DocumentLoader.PAGE);
            if (page != null) {
                out.append(" page=\"").append(page).append('"');
            }
            String section = md.getString(DocumentLoader.SECTION);
            if (section != null) {
                out.append(" section=\"").append(escape(section)).append('"');
            }
            out.append(" score=\"").append(formatScore(match.score())).append("\">\n")
                    .append(escape(segment.text())).append("\n</passage>\n");
        }
        return out.append("</retrieved_documents>").toString();
    }

    static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String formatScore(Double score) {
        return String.format(Locale.ROOT, "%.2f", score == null ? 0.0 : score);
    }
}
