package com.mh.genai.adapter;

import com.mh.genai.adapter.rag.SourceExtractor;
import com.mh.genai.exception.AiProviderUnavailableException;
import com.mh.genai.model.AiAnswer;
import com.mh.genai.model.ChatEvent;
import com.mh.genai.model.Message;
import com.mh.genai.port.AiProvider;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.agentexecutor.AgentExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Bridges the domain {@link AiProvider} port to the LangGraph4j agent (LangChain4j chat model + tools).
 * AI SDK types stay inside the adapter package (Principle II).
 */
@Component
public class SpringAiAdapter implements AiProvider {

    private static final Logger LOG = LoggerFactory.getLogger("ai.call");

    private final CompiledGraph<AgentExecutor.State> compiledGraph;
    private final ChatModel chatModel;

    /** The system prompt is configured on the agent graph itself (see {@code AiConfig}). */
    public SpringAiAdapter(CompiledGraph<AgentExecutor.State> compiledGraph, ChatModel chatModel) {
        this.compiledGraph = compiledGraph;
        this.chatModel = chatModel;
    }

    @Override
    public AiAnswer chat(String userMessage, List<Message> history) {
        try {
            return answer(userMessage, history);
        } catch (AiProviderUnavailableException e) {
            throw e;
        } catch (Exception e) {
            throw new AiProviderUnavailableException("AI provider call failed", e);
        }
    }

    @Override
    public Flux<ChatEvent> streamChat(String userMessage, List<Message> history) {
        return Mono.fromCallable(() -> answer(userMessage, history))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(e -> !(e instanceof AiProviderUnavailableException),
                        e -> new AiProviderUnavailableException("AI provider call failed", e))
                .flatMapMany(SpringAiAdapter::toEvents);
    }

    @Override
    public boolean isHealthy() {
        try {
            chatModel.chat("Respond with exactly: OK");
            return true;
        } catch (Exception e) {
            LOG.warn("AI provider health check failed: {}", e.getMessage());
            return false;
        }
    }

    /** Runs the agent graph once and turns its final state into an {@link AiAnswer}. */
    AiAnswer answer(String userMessage, List<Message> history) {
        long start = System.currentTimeMillis();
        AgentExecutor.State state = runAgent(userMessage, history);
        String text = lastAiText(state)
                .orElseThrow(() -> new AiProviderUnavailableException("Agent returned no answer", null));
        SourceExtractor.Extraction cited = SourceExtractor.extract(state.messages(), text);
        LOG.info("agent latencyMs={} sources={} contextTokensEstimate={}",
                System.currentTimeMillis() - start, cited.sources().size(), cited.contextTokensEstimate());
        return new AiAnswer(text, cited.sources(), cited.contextTokensEstimate());
    }

    static Flux<ChatEvent> toEvents(AiAnswer answer) {
        ChatEvent token = new ChatEvent.Token(answer.text());
        if (answer.sources().isEmpty()) {
            return Flux.just(token);
        }
        return Flux.just(token, new ChatEvent.Sources(answer.sources(), answer.contextTokensEstimate()));
    }

    private AgentExecutor.State runAgent(String userMessage, List<Message> history) {
        Map<String, Object> input = Map.of("messages", buildChatMessages(userMessage, history));
        return compiledGraph.invoke(GraphInput.args(input), RunnableConfig.builder().build())
                .orElseThrow(() -> new AiProviderUnavailableException("Agent returned no state", null));
    }

    static Optional<String> lastAiText(AgentExecutor.State state) {
        var msgs = state.messages();
        for (int i = msgs.size() - 1; i >= 0; i--) {
            if (msgs.get(i) instanceof AiMessage ai && ai.text() != null && !ai.text().isBlank()) {
                return Optional.of(ai.text());
            }
        }
        return Optional.empty();
    }

    private List<ChatMessage> buildChatMessages(String userMessage, List<Message> history) {
        List<ChatMessage> msgs = new ArrayList<>();
        for (Message m : history) {
            if (m.role() == Message.MessageRole.USER) {
                msgs.add(new UserMessage(m.content()));
            } else {
                msgs.add(new AiMessage(m.content()));
            }
        }
        msgs.add(new UserMessage(userMessage));
        return msgs;
    }
}
