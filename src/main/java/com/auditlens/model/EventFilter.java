package com.auditlens.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Immutable search/filter criteria for {@code SearchService}.
 *
 * <p>Conventions agreed in the plan (section 2.1 and 4.4):
 * <ul>
 *   <li>Search text is trimmed; blank text means "no keyword restriction".</li>
 *   <li>An absent event type or outcome means <em>All</em>. Selecting
 *       {@link EventOutcome#UNKNOWN} is a real constraint, distinct from All.</li>
 *   <li>All selected conditions are combined with AND.</li>
 * </ul>
 * The filter only describes criteria; matching logic lives in {@code SearchService}.
 */
public final class EventFilter {
    private static final EventFilter ALL = new EventFilter("", null, null);

    private final String searchText;
    private final EventType eventType;
    private final EventOutcome outcome;

    /**
     * @param searchText keyword, may be null or blank for no keyword restriction
     * @param eventType  category to keep, or null for All
     * @param outcome    outcome to keep, or null for All
     */
    public EventFilter(String searchText, EventType eventType, EventOutcome outcome) {
        this.searchText = Objects.requireNonNullElse(searchText, "").strip();
        this.eventType = eventType;
        this.outcome = outcome;
    }

    /** The reset state: no keyword, all categories, all outcomes. */
    public static EventFilter all() { return ALL; }

    public String getSearchText() { return searchText; }
    public Optional<EventType> getEventType() { return Optional.ofNullable(eventType); }
    public Optional<EventOutcome> getOutcome() { return Optional.ofNullable(outcome); }

    public boolean hasKeyword() { return !searchText.isEmpty(); }

    /** True when the filter keeps every event (the state after Reset). */
    public boolean isUnrestricted() { return searchText.isEmpty() && eventType == null && outcome == null; }

    public EventFilter withSearchText(String text) { return new EventFilter(text, eventType, outcome); }
    public EventFilter withEventType(EventType type) { return new EventFilter(searchText, type, outcome); }
    public EventFilter withOutcome(EventOutcome value) { return new EventFilter(searchText, eventType, value); }

    @Override public boolean equals(Object other) {
        return other instanceof EventFilter that && searchText.equals(that.searchText)
            && eventType == that.eventType && outcome == that.outcome;
    }
    @Override public int hashCode() { return Objects.hash(searchText, eventType, outcome); }
    @Override public String toString() {
        return "EventFilter[text='" + searchText + "', type=" + (eventType == null ? "All" : eventType)
            + ", outcome=" + (outcome == null ? "All" : outcome) + "]";
    }
}
