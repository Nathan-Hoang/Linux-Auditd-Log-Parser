package com.auditlens.api;

import java.util.EnumMap;
import java.util.Map;

public record SessionStatistics(int totalEvents, int validRecords, int errors,
                                 Map<EventCategory, Integer> categories,
                                 Map<EventOutcome, Integer> outcomes) {
    public SessionStatistics { categories = Map.copyOf(categories); outcomes = Map.copyOf(outcomes); }
    public static SessionStatistics from(ImportSession session) {
        var categories = new EnumMap<EventCategory, Integer>(EventCategory.class);
        var outcomes = new EnumMap<EventOutcome, Integer>(EventOutcome.class);
        for (var category : EventCategory.values()) categories.put(category, 0);
        for (var outcome : EventOutcome.values()) outcomes.put(outcome, 0);
        if (session == null) return new SessionStatistics(0, 0, 0, categories, outcomes);
        for (var event : session.events()) {
            categories.merge(event.category(), 1, Integer::sum);
            outcomes.merge(event.outcome(), 1, Integer::sum);
        }
        return new SessionStatistics(session.events().size(), session.validRecords(), session.issues().size(), categories, outcomes);
    }
}
