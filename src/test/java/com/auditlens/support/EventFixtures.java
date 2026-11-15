package com.auditlens.support;

import com.auditlens.model.*;
import java.time.Instant;
import java.util.Map;

public final class EventFixtures {
    private EventFixtures() { }
    public static final EventKey KEY = new EventKey("host-a", Instant.parse("2026-10-20T00:00:00.123456789Z"), 7);
    public static AuditRecord record(String type, int line, Map<String, String> fields) {
        return record(KEY, type, line, fields);
    }
    public static AuditRecord record(EventKey key, String type, int line, Map<String, String> fields) {
        return new AuditRecord(type, key, fields, "evidence at line " + line + ": " + type, line);
    }
}
