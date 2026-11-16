package com.auditlens.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class AuditRecord {
    private final String recordType;
    private final EventKey key;
    private final Map<String, String> fields;
    private final String rawLine;
    private final int lineNumber;

    public AuditRecord(String recordType, EventKey key, Map<String, String> fields,
                       String rawLine, int lineNumber) {
        this.recordType = Objects.requireNonNull(recordType, "recordType");
        this.key = Objects.requireNonNull(key, "key");
        this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(
            Objects.requireNonNull(fields, "fields")));
        this.rawLine = Objects.requireNonNull(rawLine, "rawLine");
        if (lineNumber < 1) {
            throw new IllegalArgumentException("Line numbers start at one");
        }
        this.lineNumber = lineNumber;
    }

    public String getRecordType() { return recordType; }
    public EventKey getKey() { return key; }
    public Map<String, String> getFields() { return fields; }
    public String getField(String name) { return fields.get(name); }
    public String getRawLine() { return rawLine; }
    public int getLineNumber() { return lineNumber; }
}
