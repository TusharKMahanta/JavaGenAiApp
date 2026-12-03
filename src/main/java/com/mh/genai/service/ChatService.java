package com.mh.genai.service;

import com.mh.genai.exception.SessionNotFoundException;
import com.mh.genai.model.AiAnswer;
import com.mh.genai.model.ChatEvent;
import com.mh.genai.model.ChatHistoryResponse;
import com.mh.genai.model.ChatRequest;
import com.mh.genai.model.ChatResponse;
import com.mh.genai.model.ConversationSession;
import com.mh.genai.model.Message;
import com.mh.genai.port.AiProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class ChatService {

    private static final Logger LOG = LoggerFactory.getLogger(ChatService.class);

    private final AiProvider aiProvider;
    private final ConcurrentHashMap<String, ConversationSession> sessions = new ConcurrentHashMap<>();
    private final AtomicLong sessionTokenCount = new AtomicLong(0);

    @Value("${ai.budget.daily-tokens:100000}")
    private long dailyTokenBudget;

    public ChatService(AiProvider aiProvider) {
        this.aiProvider = aiProvider;
    }

    public ChatResponse sendMessage(ChatRequest request) {
        if (request.message() == null || request.message().isBlank()) {
            throw new IllegalArgumentException("message must not be blank");
        }

        ConversationSession session = sessions.computeIfAbsent(
                request.sessionId(), ConversationSession::new);

        AiAnswer answer = aiProvider.chat(request.message(), session.getMessages());
        String aiResponse = answer.text();

        session.addMessage(Message.user(request.message()));
        session.addMessage(Message.ai(aiResponse));

        recordTokens(estimateTokens(request.message()) + estimateTokens(aiResponse) + answer.contextTokensEstimate());

        return ChatResponse.of(aiResponse, request.sessionId(), answer.sources());
    }

    public Flux<ChatEvent> streamMessage(String sessionId, String userMessage) {
        if (userMessage == null || userMessage.isBlank()) {
            return Flux.error(new IllegalArgumentException("message must not be blank"));
        }

        ConversationSession session = sessions.computeIfAbsent(sessionId, ConversationSession::new);
        List<Message> history = session.getMessages();

        StringBuilder reply = new StringBuilder();
        return aiProvider.streamChat(userMessage, history)
                .doOnNext(event -> {
                    if (event instanceof ChatEvent.Token token) {
                        reply.append(token.text());
                    } else if (event instanceof ChatEvent.Sources sources) {
                        recordTokens(sources.contextTokensEstimate());
                    }
                })
                .doOnComplete(() -> {
                    // Record both turns so the next prompt doesn't see an unanswered question
                    session.addMessage(Message.user(userMessage));
                    session.addMessage(Message.ai(reply.toString()));
                    recordTokens(estimateTokens(userMessage) + estimateTokens(reply.toString()));
                });
    }

    public ChatHistoryResponse getHistory(String sessionId) {
        ConversationSession session = sessions.get(sessionId);
        if (session == null) {
            throw new SessionNotFoundException(sessionId);
        }
        return ChatHistoryResponse.from(session);
    }

    public void resetSession(String sessionId) {
        ConversationSession session = sessions.get(sessionId);
        if (session == null) {
            throw new SessionNotFoundException(sessionId);
        }
        session.reset();
        LOG.debug("Session reset: {}", sessionId);
    }

    /** Counts toward the daily budget, including retrieved knowledge-base context (FR-018). */
    private void recordTokens(long tokens) {
        long total = sessionTokenCount.addAndGet(tokens);
        if (total > dailyTokenBudget) {
            LOG.warn("Daily token budget threshold exceeded: {} tokens used (budget: {})", total, dailyTokenBudget);
        }
    }

    public long tokensUsed() {
        return sessionTokenCount.get();
    }

    private long estimateTokens(String text) {
        return text == null ? 0 : text.length() / 4;
    }
}
