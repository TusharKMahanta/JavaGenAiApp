package com.example.genai.adapter;

import com.example.genai.exception.AiProviderUnavailableException;
import com.example.genai.model.Message;
import com.example.genai.port.AiProvider;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.agentexecutor.AgentExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import jakarta.annotation.PostConstruct;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Only class in the project that imports Spring AI SDK types (Principle II).
 * Bridges the domain AiProvider port to Spring AI's ChatClient.
 */
@Component
public class SpringAiAdapter implements AiProvider {

    private static final Logger LOG = LoggerFactory.getLogger("ai.call");

    @Value("classpath:prompts/system-prompt.st")
    private Resource systemPromptResource;

    private String systemPrompt;

    @Autowired
    private  CompiledGraph<AgentExecutor.State> compiledGraph;

    @Autowired
    private ChatModel chatModel;

    @Override
    public String chat(String userMessage, List<Message> history) {
        long start = System.currentTimeMillis();
        try {
            Map<String, Object> input = Map.of("messages", buildChatMessage(userMessage, history));
            String content = compiledGraph.invoke(GraphInput.args(input), RunnableConfig.builder().build())
                    .flatMap(SpringAiAdapter::lastAiText)
                    .orElseThrow(() -> new AiProviderUnavailableException("Agent returned no answer", null));

            LOG.info("agent latencyMs={}", System.currentTimeMillis() - start);
            return content;
        } catch (AiProviderUnavailableException e) {
            throw e;
        } catch (Exception e) {
            throw new AiProviderUnavailableException("AI provider call failed", e);
        }
    }

    @Override
    public Flux<String> streamChat(String userMessage, List<Message> history) {

        return Flux.defer(() -> {
            long start = System.currentTimeMillis();
            Map<String, Object> input = Map.of("messages", buildChatMessage(userMessage, history));
            return Mono.fromCallable(() -> compiledGraph.invoke(GraphInput.args(input), RunnableConfig.builder().build()))
                    .flatMap(Mono::justOrEmpty)
                    .flatMap(state -> Mono.justOrEmpty(lastAiText(state)))
                    .switchIfEmpty(Mono.error(new AiProviderUnavailableException("Agent returned no answer", null)))
                    .doOnSuccess(text -> LOG.info("agent latencyMs={}", System.currentTimeMillis() - start))
                    .onErrorMap(e -> !(e instanceof AiProviderUnavailableException),
                            e -> new AiProviderUnavailableException("AI provider call failed", e))
                    .flux();
        }).subscribeOn(Schedulers.boundedElastic());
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

    @Override
    public boolean isHealthy() {
        try {
            String response = chatModel.chat("Respond with exactly: OK");
            LOG.info(response);
            return true;
        } catch (Exception e) {
            LOG.warn("AI provider health check failed: {}", e.getMessage());
            return false;
        }
    }

    private List<dev.langchain4j.data.message.ChatMessage> buildChatMessage(
            String userMessage, List<Message> history) {
        List<dev.langchain4j.data.message.ChatMessage> msgs = new ArrayList<>();
        msgs.add(new dev.langchain4j.data.message.SystemMessage(loadSystemPrompt()));

        for (Message m : history) {
            if (m.role() == Message.MessageRole.USER) {
                msgs.add(new dev.langchain4j.data.message.UserMessage(m.content()));
            } else {
                msgs.add(new dev.langchain4j.data.message.AiMessage(m.content()));
            }
        }

        msgs.add(new dev.langchain4j.data.message.UserMessage(userMessage));
        return msgs;
    }

    @PostConstruct
    void initSystemPrompt() {
        try {
            systemPrompt = new String(systemPromptResource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            systemPrompt = "You are a helpful AI assistant.";
        }
    }

    private String loadSystemPrompt() {
        return systemPrompt;
    }
}
