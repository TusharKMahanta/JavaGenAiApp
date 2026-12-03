package com.mh.genai.model;

import java.util.Objects;

/**
 * A citation shown to the user: the knowledge-base document (and page or section) an answer drew on.
 *
 * @param document path relative to the documents folder, e.g. {@code policies/warranty.pdf}
 * @param page     1-based page number (PDF only), or {@code null}
 * @param section  nearest Markdown heading (Markdown only), or {@code null}
 */
public record SourceRef(String document, Integer page, String section) {

    public SourceRef {
        Objects.requireNonNull(document, "document must not be null");
    }

    public String displayLabel() {
        if (page != null) {
            return document + " (p. " + page + ")";
        }
        if (section != null && !section.isBlank()) {
            return document + " — " + section;
        }
        return document;
    }
}
