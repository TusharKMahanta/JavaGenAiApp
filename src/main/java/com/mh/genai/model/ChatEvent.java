package com.mh.genai.model;

import java.util.List;

/**
 * Events emitted while streaming one assistant turn.
 */
public sealed interface ChatEvent permits ChatEvent.Token, ChatEvent.Sources {

    /** A piece of the answer text. */
    record Token(String text) implements ChatEvent {
    }

    /** Knowledge-base sources cited by the answer; emitted at most once, after the last token. */
    record Sources(List<SourceRef> sources, long contextTokensEstimate) implements ChatEvent {
        public Sources {
            sources = sources == null ? List.of() : List.copyOf(sources);
        }
    }
}
