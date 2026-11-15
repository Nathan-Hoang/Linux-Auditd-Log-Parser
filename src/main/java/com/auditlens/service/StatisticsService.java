package com.auditlens.service;

import com.auditlens.model.AuditEvent;
import com.auditlens.model.AuditStatistics;
import com.auditlens.model.EventOutcome;
import com.auditlens.model.EventType;

import java.util.Collection;
import java.util.EnumMap;
import java.util.Objects;

/**
 * Stateless dataset statistics (UC-06).
 *
 * <p>Counts every event once by category and once by outcome; events with an
 * UNKNOWN outcome are counted, never dropped. All enum members are present with
 * zero counts where applicable. Pass the complete loaded dataset (not the filtered
 * table) so the counters describe the whole import; the UI labels "shown / total"
 * separately.
 */
public final class StatisticsService {

    /**
     * @throws NullPointerException if events or any event is null
     */
    public AuditStatistics calculate(Collection<AuditEvent> events) {
        Objects.requireNonNull(events, "events");
        var types = new EnumMap<EventType, Integer>(EventType.class);
        var outcomes = new EnumMap<EventOutcome, Integer>(EventOutcome.class);
        for (EventType type : EventType.values()) types.put(type, 0);
        for (EventOutcome outcome : EventOutcome.values()) outcomes.put(outcome, 0);
        int total = 0;
        for (AuditEvent event : events) {
            Objects.requireNonNull(event, "event");
            types.merge(Objects.requireNonNull(event.getEventType(), "event type"), 1, Integer::sum);
            outcomes.merge(Objects.requireNonNull(event.getOutcome(), "event outcome"), 1, Integer::sum);
            total++;
        }
        return new AuditStatistics(total, types, outcomes);
    }
}
