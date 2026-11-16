package com.auditlens.model;

import java.util.List;

public final class GenericAuditEvent extends AuditEvent {
    public GenericAuditEvent(EventKey key, List<AuditRecord> records, EventOutcome outcome) {
        super(key, records, outcome);
    }

    @Override public EventType getEventType() { return EventType.OTHER; }
    @Override public String getSummary() {
        String types = recordTypes();
        return types.isBlank() ? "Audit event" : "Audit record · " + types;
    }
}
