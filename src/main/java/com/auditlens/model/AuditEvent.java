package com.auditlens.model;

import java.util.List;
import java.util.Objects;

public abstract class AuditEvent {
    private final EventKey key;
    private final List<AuditRecord> records;
    private final EventOutcome outcome;

    protected AuditEvent(EventKey key, List<AuditRecord> records, EventOutcome outcome) {
        this.key = Objects.requireNonNull(key, "key");
        this.records = List.copyOf(Objects.requireNonNull(records, "records"));
        if (this.records.isEmpty()) {
            throw new IllegalArgumentException("An event must contain at least one record");
        }
        if (this.records.stream().anyMatch(record -> !record.getKey().equals(key))) {
            throw new IllegalArgumentException("All event records must have the event key");
        }
        this.outcome = Objects.requireNonNull(outcome, "outcome");
    }

    public final EventKey getKey() { return key; }
    public final List<AuditRecord> getRecords() { return records; }
    public final EventOutcome getOutcome() { return outcome; }

    public String getUser() {
        return firstField("acct", "uid");
    }

    public String getExecutable() {
        return firstField("exe", "comm");
    }

    public abstract EventType getEventType();
    public abstract String getSummary();

    protected final String firstField(String... names) {
        for (AuditRecord record : records) {
            for (String name : names) {
                String value = record.getField(name);
                if (value != null && !value.isBlank()) {
                    return value;
                }
            }
        }
        return null;
    }

    protected final String recordTypes() {
        return records.stream().map(AuditRecord::getRecordType).distinct()
            .collect(java.util.stream.Collectors.joining(", "));
    }
}
