package com.auditlens.model;

import java.util.List;
import java.util.Map;

public final class GenericAuditEvent extends AuditEvent {
    public GenericAuditEvent(List<AuditRecord> records, EventOutcome outcome, String user,
                             String executable, Map<String, String> details) {
        super(records, outcome, user, executable, details);
    }
    public GenericAuditEvent(EventKey key, List<AuditRecord> records, EventOutcome outcome) {
        super(key, records, outcome);
    }
    @Override public EventType getEventType() { return EventType.OTHER; }
    @Override public String getSummary() { return "Audit record · " + getDetails().getOrDefault("Record types", "Other"); }
}
