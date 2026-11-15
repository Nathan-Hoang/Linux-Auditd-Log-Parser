package com.auditlens.model;

import java.time.Instant;
import java.util.Objects;

/** Identity within one imported file. Missing source identity is the empty node. */
public record EventKey(String node, Instant timestamp, long serial) {
    public EventKey {
        node = Objects.requireNonNullElse(node, "");
        Objects.requireNonNull(timestamp, "timestamp");
    }
}
