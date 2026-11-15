package com.auditlens.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable event statistics for one dataset.
 *
 * <p>Every {@link EventType} and {@link EventOutcome} has an entry, including zero
 * counts. Category totals and outcome totals each equal {@link #getTotalEvents()};
 * the constructor rejects any other combination. Record and malformed-line counts
 * are import metadata (ParseResult / ImportSession), not event statistics.
 */
public final class AuditStatistics {
    private static final AuditStatistics EMPTY = new AuditStatistics(0, zeros(EventType.class), zeros(EventOutcome.class));

    private final int totalEvents;
    private final Map<EventType, Integer> typeCounts;
    private final Map<EventOutcome, Integer> outcomeCounts;

    public AuditStatistics(int totalEvents, Map<EventType, Integer> typeCounts,
                           Map<EventOutcome, Integer> outcomeCounts) {
        if (totalEvents < 0) throw new IllegalArgumentException("totalEvents must not be negative");
        this.totalEvents = totalEvents;
        this.typeCounts = complete(EventType.class, typeCounts, totalEvents, "event type");
        this.outcomeCounts = complete(EventOutcome.class, outcomeCounts, totalEvents, "outcome");
    }

    /** Statistics of an empty dataset (initial state and after Clear). */
    public static AuditStatistics empty() { return EMPTY; }

    public int getTotalEvents() { return totalEvents; }
    /** Unmodifiable map containing every EventType in declaration order. */
    public Map<EventType, Integer> getTypeCounts() { return typeCounts; }
    /** Unmodifiable map containing every EventOutcome in declaration order. */
    public Map<EventOutcome, Integer> getOutcomeCounts() { return outcomeCounts; }
    public int getTypeCount(EventType type) { return typeCounts.get(Objects.requireNonNull(type, "type")); }
    public int getOutcomeCount(EventOutcome outcome) { return outcomeCounts.get(Objects.requireNonNull(outcome, "outcome")); }

    private static <E extends Enum<E>> Map<E, Integer> complete(Class<E> type, Map<E, Integer> counts,
                                                                int total, String label) {
        Objects.requireNonNull(counts, label + " counts");
        var copy = new EnumMap<E, Integer>(type);
        long sum = 0;
        for (E constant : type.getEnumConstants()) {
            Integer value = counts.get(constant);
            if (value == null) throw new IllegalArgumentException("Missing " + label + " count for " + constant);
            if (value < 0) throw new IllegalArgumentException("Negative " + label + " count for " + constant);
            copy.put(constant, value);
            sum += value;
        }
        if (sum != total)
            throw new IllegalArgumentException(label + " counts sum to " + sum + ", expected " + total);
        return Collections.unmodifiableMap(copy);
    }

    private static <E extends Enum<E>> Map<E, Integer> zeros(Class<E> type) {
        var map = new EnumMap<E, Integer>(type);
        for (E constant : type.getEnumConstants()) map.put(constant, 0);
        return map;
    }

    @Override public boolean equals(Object other) {
        return other instanceof AuditStatistics that && totalEvents == that.totalEvents
            && typeCounts.equals(that.typeCounts) && outcomeCounts.equals(that.outcomeCounts);
    }
    @Override public int hashCode() { return Objects.hash(totalEvents, typeCounts, outcomeCounts); }
    @Override public String toString() {
        return "AuditStatistics[total=" + totalEvents + ", types=" + typeCounts + ", outcomes=" + outcomeCounts + "]";
    }
}
