package com.mh.genai.adapter.rag;

import dev.langchain4j.model.chat.listener.ChatModelErrorContext;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.output.TokenUsage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Logs model, token counts, latency and estimated cost for every LLM call, including each call the agent
 * graph makes (Constitution III, research R13). Local models cost nothing, so cost is 0.0.
 * Never logs prompt or response text.
 */
public class LoggingChatModelListener implements ChatModelListener {

    private static final Logger LOG = LoggerFactory.getLogger("ai.call");
    private static final String START = "ai.call.startNanos";

    @Override
    public void onRequest(ChatModelRequestContext context) {
        context.attributes().put(START, System.nanoTime());
    }

    @Override
    public void onResponse(ChatModelResponseContext context) {
        TokenUsage usage = context.chatResponse().tokenUsage();
        LOG.info("model={} inputTokens={} outputTokens={} latencyMs={} estimatedCostUsd=0.0",
                context.chatResponse().modelName(),
                usage == null || usage.inputTokenCount() == null ? 0 : usage.inputTokenCount(),
                usage == null || usage.outputTokenCount() == null ? 0 : usage.outputTokenCount(),
                elapsedMs(context.attributes().get(START)));
    }

    @Override
    public void onError(ChatModelErrorContext context) {
        LOG.warn("model call failed latencyMs={} error={}",
                elapsedMs(context.attributes().get(START)), context.error().getClass().getSimpleName());
    }

    private static long elapsedMs(Object startNanos) {
        return startNanos instanceof Long start ? (System.nanoTime() - start) / 1_000_000 : -1;
    }
}
