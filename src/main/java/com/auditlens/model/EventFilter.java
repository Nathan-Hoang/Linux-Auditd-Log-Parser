package com.auditlens.model;

import java.util.Objects;

public final class EventFilter {
    private final String searchText;
    private final EventType eventType;
    private final EventOutcome outcome;

    public EventFilter(String searchText, EventType eventType, EventOutcome outcome) {
        this.searchText = Objects.requireNonNullElse(searchText, "").strip();
        this.eventType = eventType;
        this.outcome = outcome;
    }

    public String getSearchText() { return searchText; }
    public EventType getEventType() { return eventType; }
    public EventOutcome getOutcome() { return outcome; }
}
