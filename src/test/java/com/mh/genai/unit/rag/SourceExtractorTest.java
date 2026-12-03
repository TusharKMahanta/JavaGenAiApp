package com.mh.genai.unit.rag;

import com.mh.genai.adapter.rag.SourceExtractor;
import com.mh.genai.model.SourceRef;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SourceExtractorTest {

    private static final String TWO_PASSAGES = """
            <retrieved_documents>
            <passage source="policies/warranty.pdf" page="2" score="0.82">
            The X200 warranty period is 30 months.
            </passage>
            <passage source="guide.md" section="X300" score="0.74">
            The X300 warranty period is 24 months.
            </passage>
            </retrieved_documents>""";

    private static ToolExecutionResultMessage kbResult(String text) {
        return ToolExecutionResultMessage.from("call-1", "searchKnowledgeBase", text);
    }

    private static List<ChatMessage> conversation(ChatMessage... toolResults) {
        var msgs = new java.util.ArrayList<ChatMessage>();
        msgs.add(UserMessage.from("question"));
        msgs.addAll(List.of(toolResults));
        msgs.add(AiMessage.from("answer"));
        return msgs;
    }

    @Test
    void keepsOnlySourcesCitedInTheAnswer() {
        var ex = SourceExtractor.extract(conversation(kbResult(TWO_PASSAGES)),
                "The X200 warranty is 30 months [source: policies/warranty.pdf p.2].");

        assertThat(ex.sources()).containsExactly(new SourceRef("policies/warranty.pdf", 2, null));
    }

    @Test
    void citingBothDocuments_returnsBoth_inRetrievalOrder() {
        var ex = SourceExtractor.extract(conversation(kbResult(TWO_PASSAGES)),
                "X200: 30 months [source: warranty.pdf p.2]; X300: 24 months [source: guide.md].");

        assertThat(ex.sources()).containsExactly(
                new SourceRef("policies/warranty.pdf", 2, null),
                new SourceRef("guide.md", null, "X300"));
    }

    @Test
    void samePassageRetrievedTwice_isDeduplicated() {
        var ex = SourceExtractor.extract(conversation(kbResult(TWO_PASSAGES), kbResult(TWO_PASSAGES)),
                "See warranty.pdf.");

        assertThat(ex.sources()).hasSize(1);
    }

    @Test
    void noKnowledgeBaseToolResult_returnsNoSources() {
        var other = ToolExecutionResultMessage.from("c", "execTest", TWO_PASSAGES);

        var ex = SourceExtractor.extract(conversation(other), "warranty.pdf");

        assertThat(ex.sources()).isEmpty();
        assertThat(ex.contextTokensEstimate()).isZero();
    }

    @Test
    void notFoundAnswer_returnsNoSources_evenThoughToolRan() {
        var ex = SourceExtractor.extract(conversation(kbResult(TWO_PASSAGES)),
                "I couldn't find information about the X900 in the knowledge base.");

        assertThat(ex.sources()).isEmpty();
    }

    @Test
    void malformedToolOutput_returnsNoSources_withoutThrowing() {
        var ex = SourceExtractor.extract(conversation(
                kbResult("<passage source=\"warranty.pdf\">no closing tag"),
                kbResult("<passage>text</passage>"),
                kbResult("<passage source=\"warranty.pdf\" page=\"abc\">x</passage>"),
                kbResult("No relevant passages were found in the knowledge base.")),
                "warranty.pdf");

        assertThat(ex.sources()).containsExactly(new SourceRef("warranty.pdf", null, null));
    }

    @Test
    void citationMatching_isCaseInsensitive() {
        var ex = SourceExtractor.extract(conversation(kbResult(TWO_PASSAGES)), "Per WARRANTY.PDF, 30 months.");

        assertThat(ex.sources()).extracting(SourceRef::document).containsExactly("policies/warranty.pdf");
    }

    @Test
    void escapedAttributes_areUnescaped() {
        var ex = SourceExtractor.extract(conversation(kbResult(
                "<passage source=\"r&amp;d.md\" section=\"A &lt;B&gt;\" score=\"0.9\">x</passage>")),
                "see r&d.md");

        assertThat(ex.sources()).containsExactly(new SourceRef("r&d.md", null, "A <B>"));
    }

    @Test
    void contextTokenEstimate_isPassageCharsDividedByFour() {
        String passage = "a".repeat(400);
        var ex = SourceExtractor.extract(conversation(kbResult(
                "<passage source=\"x.txt\" score=\"0.9\">" + passage + "</passage>")), "nothing cited");

        assertThat(ex.contextTokensEstimate()).isEqualTo(100);
    }
}
