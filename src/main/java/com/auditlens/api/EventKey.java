package com.auditlens.api;

import java.time.Instant;
import java.util.Objects;

/** UI boundary value, not the team's final domain class. */
public record EventKey(String node, Instant timestamp, long serial) {
    public EventKey { node = Objects.requireNonNullElse(node, ""); Objects.requireNonNull(timestamp); }
    public String display() {
        return (node.isBlank() ? "local" : node) + " / " + timestamp + " / " + serial;
    }
}
