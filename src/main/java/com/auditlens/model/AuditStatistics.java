package com.auditlens.model;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

public final class AuditStatistics {
    private final int totalEvents;
    private final Map<EventType, Integer> typeCounts;
    private final Map<EventOutcome, Integer> outcomeCounts;

    public AuditStatistics(int totalEvents, Map<EventType, Integer> typeCounts,
                           Map<EventOutcome, Integer> outcomeCounts) {
        if (totalEvents < 0) {
            throw new IllegalArgumentException("totalEvents cannot be negative");
        }
        this.totalEvents = totalEvents;
        this.typeCounts = completeCounts(EventType.class, typeCounts);
        this.outcomeCounts = completeCounts(EventOutcome.class, outcomeCounts);
        if (this.typeCounts.values().stream().mapToInt(Integer::intValue).sum() != totalEvents
            || this.outcomeCounts.values().stream().mapToInt(Integer::intValue).sum() != totalEvents) {
            throw new IllegalArgumentException("Type and outcome counts must equal totalEvents");
        }
    }

    public static AuditStatistics from(Collection<AuditEvent> events) {
        Objects.requireNonNull(events, "events");
        var typeCounts = new EnumMap<EventType, Integer>(EventType.class);
        var outcomeCounts = new EnumMap<EventOutcome, Integer>(EventOutcome.class);
        for (EventType type : EventType.values()) typeCounts.put(type, 0);
        for (EventOutcome outcome : EventOutcome.values()) outcomeCounts.put(outcome, 0);
        for (AuditEvent event : events) {
            Objects.requireNonNull(event, "events cannot contain null");
            typeCounts.merge(event.getEventType(), 1, Integer::sum);
            outcomeCounts.merge(event.getOutcome(), 1, Integer::sum);
        }
        return new AuditStatistics(events.size(), typeCounts, outcomeCounts);
    }

    public int getTotalEvents() { return totalEvents; }
    public Map<EventType, Integer> getTypeCounts() { return typeCounts; }
    public Map<EventOutcome, Integer> getOutcomeCounts() { return outcomeCounts; }
    public int getTypeCount(EventType type) { return typeCounts.get(Objects.requireNonNull(type)); }
    public int getOutcomeCount(EventOutcome outcome) { return outcomeCounts.get(Objects.requireNonNull(outcome)); }

    private static <E extends Enum<E>> Map<E, Integer> completeCounts(
            Class<E> enumType, Map<E, Integer> counts) {
        Objects.requireNonNull(counts, "counts");
        var complete = new EnumMap<E, Integer>(enumType);
        for (E value : enumType.getEnumConstants()) {
            int count = Objects.requireNonNullElse(counts.get(value), 0);
            if (count < 0) {
                throw new IllegalArgumentException("Counts cannot be negative");
            }
            complete.put(value, count);
        }
        return Collections.unmodifiableMap(complete);
    }
}
