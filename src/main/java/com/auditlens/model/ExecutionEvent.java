package com.auditlens.model;

import java.util.List;
import java.util.Map;

public final class ExecutionEvent extends AuditEvent {
    public ExecutionEvent(List<AuditRecord> records, EventOutcome outcome, String user,
                          String executable, Map<String, String> details) {
        super(records, outcome, user, executable, details);
    }
    public String getCommandLine() { return getDetails().getOrDefault("Command", ""); }
    public String getUid() { return getDetails().getOrDefault("UID", ""); }
    public String getAuditUid() { return getDetails().getOrDefault("Audit UID", ""); }
    @Override public EventType getEventType() { return EventType.EXECUTION; }
    @Override public String getSummary() {
        return "Execution activity" + (getExecutable().isBlank() ? "" : " · " + getExecutable());
    }
}
