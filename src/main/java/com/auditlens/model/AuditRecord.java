package com.auditlens.model;

import java.util.Map;
import java.util.Objects;

/** Parsed evidence. Fields are a convenience view; rawLine remains authoritative. */
public record AuditRecord(String recordType, EventKey key, Map<String, String> fields,
                          String rawLine, int lineNumber) {
    public AuditRecord {
        Objects.requireNonNull(recordType, "recordType");
        if (recordType.isBlank()) throw new IllegalArgumentException("Empty record type");
        Objects.requireNonNull(key, "key");
        fields = Map.copyOf(fields);
        Objects.requireNonNull(rawLine, "rawLine");
        if (lineNumber < 1) throw new IllegalArgumentException("Line numbers start at one");
    }

    /** Missing fields return null; no decoding or account lookup is performed here. */
    public String getField(String name) { return fields.get(name); }
}
