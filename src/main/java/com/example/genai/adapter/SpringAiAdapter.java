package com.example.genai.adapter;

import com.example.genai.exception.AiProviderUnavailableException;
import com.example.genai.model.Message;
import com.example.genai.port.AiProvider;
import dev.langchain4j.data.message.AiMessage;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.agentexecutor.AgentExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Only class in the project that imports Spring AI SDK types (Principle II).
 * Bridges the domain AiProvider port to Spring AI's ChatClient.
 */
@Component
public class SpringAiAdapter implements AiProvider {

    private static final Logger LOG = LoggerFactory.getLogger("ai.call");

    private  ChatClient chatClient;

    @Value("classpath:prompts/system-prompt.st")
    private Resource systemPromptResource;

    @Autowired
    private  CompiledGraph<AgentExecutor.State> compiledGraph;

    /*public SpringAiAdapter(ChatClient chatClient) {
        this.chatClient = chatClient;
    }*/

    @Override
    public String chat(String userMessage, List<Message> history) {
        long start = System.currentTimeMillis();
        try {
            var messages = buildMessages(userMessage, history);
            ChatResponse response = chatClient.prompt()
                    .messages(messages)
                    .call()
                    .chatResponse();

            String content = response.getResult().getOutput().getText();
            long latency = System.currentTimeMillis() - start;

            var usage = response.getMetadata().getUsage();
            long inputTokens = usage != null ? usage.getPromptTokens() : 0;
            long outputTokens = usage != null ? usage.getCompletionTokens() : 0;
            double estimatedCost = estimateCost(inputTokens, outputTokens);

            LOG.info("model={} inputTokens={} outputTokens={} latencyMs={} estimatedCostUsd={}",
                    response.getMetadata().getModel(), inputTokens, outputTokens, latency, estimatedCost);

            return content;
        } catch (Exception e) {
            throw new AiProviderUnavailableException("AI provider call failed", e);
        }
    }

    @Override
    public Flux<String> streamChat(String userMessage, List<Message> history) {

        return Flux.<String>create(sink -> {
            try {
                String[] message= new String[1];
                compiledGraph.stream(
                        Map.of("messages", buildChatMessage(userMessage, history))
                ).forEach(output -> {
                    output.state().messages().stream()
                            .filter(AiMessage.class::isInstance)
                            .map(AiMessage.class::cast)
                            .map(AiMessage::text)
                            .filter(Objects::nonNull)
                            .findFirst()
                            .ifPresent(m-> message[0]=m);
                });
                sink.next(message[0]);
                sink.complete();
            } catch (Exception e) {
                sink.error(e);
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public boolean isHealthy() {
        try {
            chatClient.prompt()
                    .user("ping")
                    .call()
                    .content();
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

    private List<org.springframework.ai.chat.messages.Message> buildMessages(
            String userMessage, List<Message> history) {
        List<org.springframework.ai.chat.messages.Message> msgs = new ArrayList<>();
        msgs.add(new SystemMessage(loadSystemPrompt()));

        for (Message m : history) {
            if (m.role() == Message.MessageRole.USER) {
                msgs.add(new UserMessage(m.content()));
            } else {
                msgs.add(new AssistantMessage(m.content()));
            }
        }

        msgs.add(new UserMessage(userMessage));
        return msgs;
    }

    private String loadSystemPrompt() {
        try {
            return new String(systemPromptResource.getInputStream().readAllBytes());
        } catch (Exception e) {
            return "You are a helpful AI assistant.";
        }
    }

    private double estimateCost(long inputTokens, long outputTokens) {
        // GPT-4o-mini pricing approximation (USD per 1M tokens)
        return (inputTokens * 0.15 + outputTokens * 0.60) / 1_000_000.0;
    }
}
