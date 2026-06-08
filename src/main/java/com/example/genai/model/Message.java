package com.example.genai.model;

import java.time.Instant;
import java.util.UUID;

public record Message(UUID id, MessageRole role, String content, Instant timestamp) {

    public enum MessageRole {
        USER,
        AI
    }

    public static Message user(String content) {
        return new Message(UUID.randomUUID(), MessageRole.USER, content, Instant.now());
    }

    public static Message ai(String content) {
        return new Message(UUID.randomUUID(), MessageRole.AI, content, Instant.now());
    }
}
