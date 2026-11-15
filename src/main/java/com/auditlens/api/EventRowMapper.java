package com.auditlens.api;

import com.auditlens.model.AuditEvent;

/** One-way projection; domain objects never depend on presentation DTOs or JavaFX. */
public final class EventRowMapper {
    private EventRowMapper() { }

    public static EventRow from(AuditEvent event) {
        var key = event.getKey();
        return new EventRow(new EventKey(key.node(), key.timestamp(), key.serial()),
            EventCategory.valueOf(event.getEventType().name()), EventOutcome.valueOf(event.getOutcome().name()),
            event.getUser().isBlank() ? "Unknown" : event.getUser(),
            event.getExecutable().isBlank() ? "Unknown" : event.getExecutable(), event.getSummary(),
            event.getRecords().stream().map(r -> new RecordRow(r.lineNumber(), r.recordType(), r.rawLine())).toList(),
            event.getDetails());
    }
}
