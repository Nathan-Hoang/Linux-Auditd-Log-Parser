package com.auditlens.model;

import java.util.List;

public final class SystemEvent extends AuditEvent {
    private final String action;
    private final String service;

    public SystemEvent(EventKey key, List<AuditRecord> records, EventOutcome outcome,
                       String action, String service) {
        super(key, records, outcome);
        this.action = action;
        this.service = service;
    }

    @Override public EventType getEventType() { return EventType.SYSTEM; }
    public String getAction() { return action; }
    public String getService() { return service; }

    @Override public String getSummary() {
        if (action != null && !action.isBlank() && service != null && !service.isBlank()) {
            return action + " · " + service;
        }
        if (service != null && !service.isBlank()) {
            return "System activity · " + service;
        }
        return action == null || action.isBlank() ? "System activity" : "System activity · " + action;
    }
}
