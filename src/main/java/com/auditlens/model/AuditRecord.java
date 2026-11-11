package com.auditlens.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** One source record. The raw line is authoritative when the convenience field map is partial. */
public record AuditRecord(String recordType, EventKey key, Map<String, String> fields,
                          String rawLine, int lineNumber) {
    public AuditRecord {
        Objects.requireNonNull(recordType, "recordType");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(rawLine, "rawLine");
        fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
        fields.forEach((name, value) -> {
            Objects.requireNonNull(name, "field name");
            Objects.requireNonNull(value, "field value");
        });
        if (recordType.isBlank()) throw new IllegalArgumentException("recordType must not be blank");
        if (lineNumber < 1) throw new IllegalArgumentException("lineNumber must be positive");
    }

    public String getRecordType() { return recordType; }
    public EventKey getKey() { return key; }
    public Map<String, String> getFields() { return fields; }
    public String getRawLine() { return rawLine; }
    public int getLineNumber() { return lineNumber; }
    /** Returns null for a missing field; an explicitly quoted empty value remains "". */
    public String getField(String name) { return fields.get(name); }
}
