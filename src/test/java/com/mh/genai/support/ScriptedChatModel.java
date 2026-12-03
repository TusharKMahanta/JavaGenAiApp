package com.mh.genai.support;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/**
 * Deterministic stand-in for the LLM. A {@link Function} decides each reply from the messages it receives,
 * so tests can script "call the tool, then answer" flows without Ollama.
 */
public class ScriptedChatModel implements ChatModel {

    private volatile Function<List<ChatMessage>, AiMessage> script;
    private final List<List<ChatMessage>> requests = new CopyOnWriteArrayList<>();

    public ScriptedChatModel(Function<List<ChatMessage>, AiMessage> script) {
        this.script = script;
    }

    /** Always answers with the same text and never calls a tool. */
    public static ScriptedChatModel answering(String text) {
        return new ScriptedChatModel(msgs -> AiMessage.from(text));
    }

    /**
     * First searches the knowledge base with {@code query}, then answers with {@code finalAnswer}
     * once the tool result is in the conversation.
     */
    public static ScriptedChatModel searchingThenAnswering(String query, String finalAnswer) {
        return new ScriptedChatModel(msgs -> {
            if (last(msgs) instanceof ToolExecutionResultMessage) {
                return AiMessage.from(finalAnswer);
            }
            return AiMessage.from(ToolExecutionRequest.builder()
                    .id("call-1")
                    .name("searchKnowledgeBase")
                    .arguments("{\"query\":\"" + query + "\"}")
                    .build());
        });
    }

    /** Replaces the script, e.g. per test when one Spring context is shared. */
    public void setScript(ScriptedChatModel other) {
        this.script = other.script;
        requests.clear();
    }

    @Override
    public ChatResponse doChat(ChatRequest request) {
        requests.add(List.copyOf(request.messages()));
        return ChatResponse.builder().aiMessage(script.apply(request.messages())).build();
    }

    public List<List<ChatMessage>> requests() {
        return requests;
    }

    /** Text of the tool result the model saw last, or null if no tool ran. */
    public String lastToolResult() {
        for (int i = requests.size() - 1; i >= 0; i--) {
            if (last(requests.get(i)) instanceof ToolExecutionResultMessage r) {
                return r.text();
            }
        }
        return null;
    }

    public String lastUserText() {
        List<ChatMessage> msgs = requests.get(requests.size() - 1);
        for (int i = msgs.size() - 1; i >= 0; i--) {
            if (msgs.get(i) instanceof UserMessage u) {
                return u.singleText();
            }
        }
        return null;
    }

    private static ChatMessage last(List<ChatMessage> msgs) {
        return msgs.isEmpty() ? null : msgs.get(msgs.size() - 1);
    }
}
