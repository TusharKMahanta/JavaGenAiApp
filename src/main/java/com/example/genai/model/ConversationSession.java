package com.example.genai.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class ConversationSession {

    private final String sessionId;
    private final List<Message> messages = new CopyOnWriteArrayList<>();
    private final Instant createdAt = Instant.now();
    private volatile Instant lastActiveAt = Instant.now();

    public ConversationSession(String sessionId) {
        this.sessionId = sessionId;
    }

    public void addMessage(Message message) {
        messages.add(message);
        lastActiveAt = Instant.now();
    }

    public List<Message> getMessages() {
        return Collections.unmodifiableList(new ArrayList<>(messages));
    }

    public void reset() {
        messages.clear();
        lastActiveAt = Instant.now();
    }

    public String getSessionId() {
        return sessionId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastActiveAt() {
        return lastActiveAt;
    }
}
