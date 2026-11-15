package com.auditlens.model;

import java.util.List;
import java.util.Map;

public final class SystemEvent extends AuditEvent {
    public SystemEvent(List<AuditRecord> records, EventOutcome outcome, String user,
                       String executable, Map<String, String> details) {
        super(records, outcome, user, executable, details);
    }
    public String getAction() { return getDetails().getOrDefault("Action", "System activity"); }
    public String getService() { return getDetails().getOrDefault("Service", ""); }
    @Override public EventType getEventType() { return EventType.SYSTEM; }
    @Override public String getSummary() {
        return getAction() + (getService().isBlank() ? "" : " · " + getService());
    }
}
