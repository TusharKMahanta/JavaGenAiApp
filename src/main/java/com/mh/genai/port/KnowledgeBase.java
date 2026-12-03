package com.mh.genai.port;

import com.mh.genai.model.KnowledgeBaseStatus;

/**
 * Read-only view of the document knowledge base (no runtime management, FR-015).
 * No SDK-specific types appear here (Principle II).
 */
public interface KnowledgeBase {

    KnowledgeBaseStatus status();
}
