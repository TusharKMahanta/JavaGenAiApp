package com.mh.genai.adapter;

import com.mh.genai.exception.AiProviderUnavailableException;
import com.mh.genai.model.AiAnswer;
import com.mh.genai.model.ChatEvent;
import com.mh.genai.adapter.rag.DocumentLoader;
import com.mh.genai.adapter.rag.KnowledgeBaseIndex;
import com.mh.genai.adapter.rag.KnowledgeBaseTool;
import com.mh.genai.adapter.rag.PrefixedEmbeddingModel;
import com.mh.genai.adapter.rag.RagProperties;
import com.mh.genai.model.Message;
import com.mh.genai.model.SourceRef;
import com.mh.genai.support.FakeEmbeddingModel;
import com.mh.genai.support.RagFixtures;
import com.mh.genai.support.RagTestSupport;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;
import com.mh.genai.support.ScriptedChatModel;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.agentexecutor.AgentExecutor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Adapter contract tests with a scripted LLM (Constitution V: deterministic, no live provider).
 */
class SpringAiAdapterTest {

    static CompiledGraph<AgentExecutor.State> graph(ChatModel model, Object... tools) throws Exception {
        var builder = AgentExecutor.builder().chatModel(model)
                .systemMessage(SystemMessage.from("You are a test assistant."));
        if (tools.length > 0) {
            builder.toolsFromObject(tools);
        }
        return builder.build().compile();
    }

    static SpringAiAdapter adapter(ChatModel model, Object... tools) throws Exception {
        return new SpringAiAdapter(graph(model, tools), model);
    }

    @Test
    void chat_returnsAiContent_whenModelResponds() throws Exception {
        AiAnswer answer = adapter(ScriptedChatModel.answering("Hello from stub")).chat("Hello", List.of());

        assertThat(answer.text()).isEqualTo("Hello from stub");
        assertThat(answer.sources()).isEmpty();
    }

    @Test
    void chat_includesSystemPromptAndHistoryMessages() throws Exception {
        var model = ScriptedChatModel.answering("More about Java");
        List<Message> history = List.of(
                Message.user("What is Java?"),
                Message.ai("Java is a programming language."));

        adapter(model).chat("Tell me more", history);

        var sent = model.requests().get(0);
        assertThat(sent).hasSize(4);
        assertThat(sent.stream().filter(m -> m instanceof SystemMessage)).hasSize(1);
        assertThat(((SystemMessage) sent.get(0)).text()).isEqualTo("You are a test assistant.");
        assertThat(sent.get(1)).isInstanceOf(UserMessage.class);
        assertThat(sent.get(2)).isInstanceOf(AiMessage.class);
        assertThat(model.lastUserText()).isEqualTo("Tell me more");
    }

    @Test
    void chat_throwsProviderUnavailable_whenModelFails() throws Exception {
        var failing = new ScriptedChatModel(msgs -> {
            throw new IllegalStateException("connection refused");
        });

        assertThatThrownBy(() -> adapter(failing).chat("Hi", List.of()))
                .isInstanceOf(AiProviderUnavailableException.class);
    }

    @Test
    void streamChat_emitsSingleToken_whenNoSources() throws Exception {
        List<ChatEvent> events = adapter(ScriptedChatModel.answering("Streamed answer"))
                .streamChat("Hi", List.of()).collectList().block();

        assertThat(events).containsExactly(new ChatEvent.Token("Streamed answer"));
    }

    @Test
    void streamChat_mapsFailureToProviderUnavailable() throws Exception {
        var failing = new ScriptedChatModel(msgs -> {
            throw new IllegalStateException("boom");
        });

        assertThatThrownBy(() -> adapter(failing).streamChat("Hi", List.of()).blockLast())
                .isInstanceOf(AiProviderUnavailableException.class);
    }

    @Test
    void isHealthy_reflectsModelReachability() throws Exception {
        assertThat(adapter(ScriptedChatModel.answering("OK")).isHealthy()).isTrue();

        var failing = new ScriptedChatModel(msgs -> {
            throw new IllegalStateException("down");
        });
        assertThat(adapter(failing).isHealthy()).isFalse();
    }

    // ---- US1 / US2: knowledge-base tool in the real agent graph ----

    private static KnowledgeBaseTool readyTool(Path docs) {
        var index = new KnowledgeBaseIndex(RagProperties.defaults(docs), RagTestSupport.ai("ollama"),
                new DocumentLoader(DataSize.ofMegabytes(20)),
                new PrefixedEmbeddingModel(new FakeEmbeddingModel(), true), new InMemoryEmbeddingStore<TextSegment>());
        RagTestSupport.ingest(index);
        return new KnowledgeBaseTool(index);
    }

    @Test
    void chat_callsKnowledgeBaseTool_andReturnsGroundedAnswerWithSources(@TempDir Path docs) throws Exception {
        RagFixtures.standardSet(docs);
        var model = ScriptedChatModel.searchingThenAnswering("X200 warranty period",
                "The X200 warranty is 30 months [source: warranty.pdf p.2].");

        AiAnswer answer = adapter(model, readyTool(docs)).chat("How long is the X200 warranty?", List.of());

        assertThat(answer.text()).isEqualTo("The X200 warranty is 30 months [source: warranty.pdf p.2].");
        assertThat(model.lastToolResult()).contains("<passage source=\"warranty.pdf\" page=\"2\"")
                .contains(RagFixtures.X200_FACT);
        assertThat(answer.sources()).containsExactly(new SourceRef("warranty.pdf", 2, null));
        assertThat(answer.contextTokensEstimate()).isPositive();
    }

    @Test
    void streamChat_emitsTokenThenSources(@TempDir Path docs) throws Exception {
        RagFixtures.standardSet(docs);
        var model = ScriptedChatModel.searchingThenAnswering("X200 warranty period",
                "30 months [source: warranty.pdf p.2].");

        List<ChatEvent> events = adapter(model, readyTool(docs))
                .streamChat("X200 warranty?", List.of()).collectList().block();

        assertThat(events).hasSize(2);
        assertThat(events.get(0)).isEqualTo(new ChatEvent.Token("30 months [source: warranty.pdf p.2]."));
        assertThat(events.get(1)).isInstanceOfSatisfying(ChatEvent.Sources.class, s ->
                assertThat(s.sources()).containsExactly(new SourceRef("warranty.pdf", 2, null)));
    }

    @Test
    void notFoundAnswer_hasNoSources(@TempDir Path docs) throws Exception {
        RagFixtures.standardSet(docs);
        var model = ScriptedChatModel.searchingThenAnswering("X900 warranty",
                "I couldn't find information about the X900 in the knowledge base.");

        AiAnswer answer = adapter(model, readyTool(docs)).chat("What is the X900 warranty?", List.of());

        assertThat(answer.sources()).isEmpty();
        assertThat(model.lastToolResult()).isEqualTo("No relevant passages were found in the knowledge base.");
    }
}
