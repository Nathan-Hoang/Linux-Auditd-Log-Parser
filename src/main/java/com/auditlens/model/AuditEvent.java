package com.auditlens.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Immutable event referencing the original records, including duplicates and unknown types. */
public abstract class AuditEvent {
    private final EventKey key;
    private final List<AuditRecord> records;
    private final EventOutcome outcome;
    private final String user;
    private final String executable;
    private final Map<String, String> details;

    protected AuditEvent(List<AuditRecord> records, EventOutcome outcome, String user,
                         String executable, Map<String, String> details) {
        this.records = List.copyOf(records);
        if (this.records.isEmpty()) throw new IllegalArgumentException("An event needs records");
        key = this.records.getFirst().key();
        if (this.records.stream().anyMatch(r -> !key.equals(r.key())))
            throw new IllegalArgumentException("An event must have exactly one key");
        this.outcome = Objects.requireNonNull(outcome, "outcome");
        this.user = Objects.requireNonNullElse(user, "");
        this.executable = Objects.requireNonNullElse(executable, "");
        this.details = Map.copyOf(details);
    }

    public final EventKey getKey() { return key; }
    public final List<AuditRecord> getRecords() { return records; }
    public final EventOutcome getOutcome() { return outcome; }
    public final String getUser() { return user; }
    public final String getExecutable() { return executable; }
    public final Map<String, String> getDetails() { return details; }
    public abstract EventType getEventType();
    public abstract String getSummary();
}
