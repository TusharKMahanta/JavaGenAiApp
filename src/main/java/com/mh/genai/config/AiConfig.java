package com.mh.genai.config;

import com.mh.genai.adapter.AiProperties;
import com.mh.genai.adapter.rag.KnowledgeBaseIndex;
import com.mh.genai.adapter.rag.KnowledgeBaseTool;
import com.mh.genai.adapter.rag.LoggingChatModelListener;
import com.mh.genai.adapter.rag.RagProperties;
import com.mh.genai.tool.TestTool;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.agentexecutor.AgentExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Configuration
@EnableConfigurationProperties({AiProperties.class, RagProperties.class})
public class AiConfig {

    private static final Logger LOG = LoggerFactory.getLogger(AiConfig.class);
    private static final String FALLBACK_SYSTEM_PROMPT = "You are a helpful AI assistant.";

    @Bean
    public ChatModel chatModel(AiProperties ai) {
        return OllamaChatModel.builder()
                .baseUrl(ai.ollama().baseUrl())
                .modelName(ai.ollama().chatModel())
                .temperature(0.7)
                .listeners(List.of(new LoggingChatModelListener()))
                .build();
    }

    @Bean
    public CompiledGraph<AgentExecutor.State> agentExecutor(
            ChatModel chatModel,
            KnowledgeBaseIndex knowledgeBase,
            KnowledgeBaseTool knowledgeBaseTool,
            @Value("classpath:prompts/system-prompt.st") Resource systemPrompt) throws GraphStateException {
        var builder = AgentExecutor.builder()
                .chatModel(chatModel)
                .systemMessage(SystemMessage.from(readPrompt(systemPrompt)))
                .toolsFromObject(new TestTool());
        // FR-016: the knowledge-base tool exists only when the knowledge base is enabled and the provider is local
        if (!knowledgeBase.isDisabled()) {
            builder.toolsFromObject(knowledgeBaseTool);
        }
        return builder.build().compile();
    }

    static String readPrompt(Resource resource) {
        try {
            return new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            LOG.warn("System prompt could not be loaded, using fallback: {}", e.getMessage());
            return FALLBACK_SYSTEM_PROMPT;
        }
    }
}
