package com.example.genai.config;

import com.example.genai.tool.TestTool;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.agentexecutor.AgentExecutor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfig {

    @Bean
    public ChatModel chatModel() {
        return OllamaChatModel.builder()
                .baseUrl("http://localhost:11434")
                .modelName("qwen3.5")
                .temperature(0.7)
                .build();
    }

    @Bean
    public CompiledGraph<AgentExecutor.State> agentExecutor(ChatModel chatModel) throws GraphStateException {
        return AgentExecutor.builder()
                .chatModel(chatModel)
                .toolsFromObject(new TestTool())
                .build()
                .compile();
    }
}
