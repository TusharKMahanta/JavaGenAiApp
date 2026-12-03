package com.mh.genai.adapter.rag;

import com.mh.genai.model.SourceRef;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the knowledge-base tool results in a finished agent run into citations (research R7).
 * Only sources whose file name appears in the answer are kept, so an answer that says "not found"
 * shows no sources even though the tool ran (FR-008). Malformed tool output yields no sources, never an error.
 */
public final class SourceExtractor {

    private static final Pattern PASSAGE = Pattern.compile("<passage\\s+([^>]*)>(.*?)</passage>", Pattern.DOTALL);
    private static final Pattern ATTRIBUTE = Pattern.compile("(\\w+)=\"([^\"]*)\"");

    private SourceExtractor() {
    }

    public record Extraction(List<SourceRef> sources, long contextTokensEstimate) {
    }

    public static Extraction extract(List<ChatMessage> messages, String answerText) {
        String answer = answerText == null ? "" : answerText.toLowerCase(Locale.ROOT);
        Set<SourceRef> cited = new LinkedHashSet<>();
        long contextChars = 0;
        for (ChatMessage message : messages) {
            if (!(message instanceof ToolExecutionResultMessage result)
                    || !KnowledgeBaseTool.TOOL_NAME.equals(result.toolName()) || result.text() == null) {
                continue;
            }
            Matcher passage = PASSAGE.matcher(result.text());
            while (passage.find()) {
                contextChars += passage.group(2).length();
                SourceRef ref = toSourceRef(attributes(passage.group(1)));
                if (ref != null && answer.contains(fileName(ref.document()).toLowerCase(Locale.ROOT))) {
                    cited.add(ref);
                }
            }
        }
        return new Extraction(List.copyOf(cited), contextChars / 4);
    }

    private static Map<String, String> attributes(String raw) {
        Map<String, String> attrs = new HashMap<>();
        Matcher m = ATTRIBUTE.matcher(raw);
        while (m.find()) {
            attrs.put(m.group(1), unescape(m.group(2)));
        }
        return attrs;
    }

    private static SourceRef toSourceRef(Map<String, String> attrs) {
        String source = attrs.get("source");
        if (source == null || source.isBlank()) {
            return null;
        }
        Integer page = null;
        try {
            page = attrs.containsKey("page") ? Integer.valueOf(attrs.get("page")) : null;
        } catch (NumberFormatException ignored) {
            page = null;
        }
        return new SourceRef(source, page, attrs.get("section"));
    }

    private static String fileName(String path) {
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private static String unescape(String s) {
        return s.replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }
}
