package com.example.genai.model;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

public record ChatHistoryResponse(String sessionId, List<MessageView> messages) {

    public record MessageView(String role, String content, String timestamp) {

        private static final DateTimeFormatter FMT =
                DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

        public static MessageView from(Message message) {
            return new MessageView(
                    message.role().name(),
                    message.content(),
                    FMT.format(message.timestamp())
            );
        }
    }

    public static ChatHistoryResponse from(ConversationSession session) {
        List<MessageView> views = session.getMessages().stream()
                .map(MessageView::from)
                .toList();
        return new ChatHistoryResponse(session.getSessionId(), views);
    }
}
