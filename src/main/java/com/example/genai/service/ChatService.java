package com.example.genai.service;

import com.example.genai.exception.SessionNotFoundException;
import com.example.genai.model.ChatHistoryResponse;
import com.example.genai.model.ChatRequest;
import com.example.genai.model.ChatResponse;
import com.example.genai.model.ConversationSession;
import com.example.genai.model.Message;
import com.example.genai.port.AiProvider;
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

        String aiResponse = aiProvider.chat(request.message(), session.getMessages());

        session.addMessage(Message.user(request.message()));
        session.addMessage(Message.ai(aiResponse));

        long total = sessionTokenCount.addAndGet(estimateTokens(request.message()) + estimateTokens(aiResponse));
        if (total > dailyTokenBudget) {
            LOG.warn("Daily token budget threshold exceeded: {} tokens used (budget: {})", total, dailyTokenBudget);
        }

        return ChatResponse.of(aiResponse, request.sessionId());
    }

    public Flux<String> streamMessage(String sessionId, String userMessage) {
        if (userMessage == null || userMessage.isBlank()) {
            return Flux.error(new IllegalArgumentException("message must not be blank"));
        }

        ConversationSession session = sessions.computeIfAbsent(sessionId, ConversationSession::new);
        List<Message> history = session.getMessages();

        StringBuilder reply = new StringBuilder();
        return aiProvider.streamChat(userMessage, history)
                .doOnNext(reply::append)
                .doOnComplete(() -> {
                    // Record both turns so the next prompt doesn't see an unanswered question
                    session.addMessage(Message.user(userMessage));
                    session.addMessage(Message.ai(reply.toString()));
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

    private long estimateTokens(String text) {
        return text == null ? 0 : text.length() / 4;
    }
}
