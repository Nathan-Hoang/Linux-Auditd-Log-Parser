package com.auditlens.model;

import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;

/** Domain identity within one imported file; an absent source node is the empty string. */
public record EventKey(String node, Instant timestamp, long serial) implements Comparable<EventKey> {
    private static final Comparator<EventKey> ORDER = Comparator.comparing(EventKey::timestamp)
        .thenComparingLong(EventKey::serial).thenComparing(EventKey::node);
    public EventKey {
        node = Objects.requireNonNullElse(node, "");
        Objects.requireNonNull(timestamp, "timestamp");
        if (serial < 0) throw new IllegalArgumentException("serial must be nonnegative");
    }

    public String getNode() { return node; }
    public Instant getTimestamp() { return timestamp; }
    public long getSerial() { return serial; }

    @Override public int compareTo(EventKey other) { return ORDER.compare(this, Objects.requireNonNull(other)); }
}
