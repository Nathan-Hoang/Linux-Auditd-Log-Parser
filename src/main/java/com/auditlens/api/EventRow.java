package com.auditlens.api;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Immutable presentation DTO. Map your team's AuditEvent to this at the gateway. */
public record EventRow(EventKey key, EventCategory category, EventOutcome outcome,
                       String user, String process, String summary,
                       List<RecordRow> records, Map<String, String> fields) {
    public EventRow {
        Objects.requireNonNull(key); Objects.requireNonNull(category); Objects.requireNonNull(outcome);
        user = Objects.requireNonNullElse(user, "Unknown");
        process = Objects.requireNonNullElse(process, "Unknown");
        summary = Objects.requireNonNullElse(summary, "No summary available");
        records = List.copyOf(records); fields = Map.copyOf(fields);
        if (records.isEmpty()) throw new IllegalArgumentException("An event must retain at least one record");
    }
    public String rawText() {
        return records.stream().map(RecordRow::rawLine).collect(java.util.stream.Collectors.joining("\n"));
    }
}
