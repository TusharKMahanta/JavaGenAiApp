package com.mh.genai.adapter.rag;

/**
 * One file found in the documents folder and what happened to it during ingestion.
 */
public record KnowledgeDocument(
        String path,
        Format format,
        long sizeBytes,
        String sha256,
        Status status,
        RejectionReason rejectionReason,
        int passages
) {

    public enum Format {
        PDF,
        DOCX,
        MARKDOWN,
        TEXT
    }

    public enum Status {
        LOADED,
        REJECTED
    }

    public enum RejectionReason {
        UNSUPPORTED_FORMAT,
        TOO_LARGE,
        DUPLICATE,
        UNREADABLE,
        NO_TEXT
    }

    static KnowledgeDocument loaded(String path, Format format, long size, String sha256) {
        return new KnowledgeDocument(path, format, size, sha256, Status.LOADED, null, 0);
    }

    static KnowledgeDocument rejected(String path, Format format, long size, String sha256, RejectionReason reason) {
        return new KnowledgeDocument(path, format, size, sha256, Status.REJECTED, reason, 0);
    }

    KnowledgeDocument withPassages(int count) {
        return new KnowledgeDocument(path, format, sizeBytes, sha256, status, rejectionReason, count);
    }

    public boolean isLoaded() {
        return status == Status.LOADED;
    }
}
