package com.auditlens.model;

import java.util.List;
import java.util.LinkedHashMap;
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

    /** Member 1's explicit-key contract; retain the existing immutable event boundary. */
    protected AuditEvent(EventKey key, List<AuditRecord> records, EventOutcome outcome) {
        this(checkedRecords(key, records), outcome, "", "", modelDetails(records));
    }

    protected static List<AuditRecord> checkedRecords(EventKey key, List<AuditRecord> records) {
        Objects.requireNonNull(key, "key");
        var copy = List.copyOf(records);
        if (copy.isEmpty() || copy.stream().anyMatch(r -> !key.equals(r.key())))
            throw new IllegalArgumentException("An event needs records with its explicit key");
        return copy;
    }

    /** Derive display/search details from typed constructor inputs, never from arbitrary raw fields. */
    protected static Map<String, String> modelDetails(List<AuditRecord> records, String... pairs) {
        var result = new LinkedHashMap<String, String>();
        result.put("Record types", records.stream().map(AuditRecord::recordType).distinct()
            .collect(java.util.stream.Collectors.joining(" · ")));
        for (int i = 0; i < pairs.length; i += 2) {
            if (pairs[i + 1] != null && !pairs[i + 1].isBlank()) result.put(pairs[i], pairs[i + 1]);
        }
        return result;
    }

    protected static String uidUser(String uid) { return uid == null || uid.isBlank() ? "" : "uid:" + uid; }

    public final EventKey getKey() { return key; }
    public final List<AuditRecord> getRecords() { return records; }
    public final EventOutcome getOutcome() { return outcome; }
    public final String getUser() { return user; }
    public final String getExecutable() { return executable; }
    public final Map<String, String> getDetails() { return details; }
    public abstract EventType getEventType();
    public abstract String getSummary();
}
