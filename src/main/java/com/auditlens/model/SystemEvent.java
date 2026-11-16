package com.auditlens.model;

import java.util.List;
import java.util.Map;

public final class SystemEvent extends AuditEvent {
    private final String action;
    private final String service;
    public SystemEvent(List<AuditRecord> records, EventOutcome outcome, String user,
                       String executable, Map<String, String> details) {
        super(records, outcome, user, executable, details);
        action = getDetails().getOrDefault("Action", "System activity");
        service = getDetails().getOrDefault("Service", "");
    }

    public SystemEvent(EventKey key, List<AuditRecord> records, EventOutcome outcome, String action, String service) {
        this(checkedRecords(key, records), outcome, "", "", modelDetails(records, "Action", action, "Service", service));
    }
    public String getAction() { return action; }
    public String getService() { return service; }
    @Override public EventType getEventType() { return EventType.SYSTEM; }
    @Override public String getSummary() {
        return getAction() + (getService().isBlank() ? "" : " · " + getService());
    }
}
