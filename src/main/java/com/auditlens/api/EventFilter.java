package com.auditlens.api;

import java.util.Objects;

/** null category/outcome means All; UNKNOWN is an actual outcome. */
public record EventFilter(String text, EventCategory category, EventOutcome outcome) {
    public EventFilter { text = Objects.requireNonNullElse(text, "").strip(); }
}
