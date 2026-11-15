package com.auditlens.model;

import java.time.Instant;
import java.util.Objects;

/** Domain identity within one imported file; an absent source node is the empty string. */
public record EventKey(String node, Instant timestamp, long serial) {
    public EventKey {
        node = Objects.requireNonNullElse(node, "");
        Objects.requireNonNull(timestamp, "timestamp");
        if (serial < 0) throw new IllegalArgumentException("serial must be nonnegative");
    }

    public String getNode() { return node; }
    public Instant getTimestamp() { return timestamp; }
    public long getSerial() { return serial; }
}
