package com.auditlens.model;

import java.util.List;
import java.util.Map;

public final class AuthenticationEvent extends AuditEvent {
    public AuthenticationEvent(List<AuditRecord> records, EventOutcome outcome, String user,
                               String executable, Map<String, String> details) {
        super(records, outcome, user, executable, details);
    }
    public String getUsername() { return getDetails().getOrDefault("Account", ""); }
    public String getTerminal() { return getDetails().getOrDefault("Terminal", ""); }
    public String getSourceAddress() { return getDetails().getOrDefault("Source address", ""); }
    public String getAction() { return getDetails().getOrDefault("Action", "Authentication-related activity"); }
    @Override public EventType getEventType() { return EventType.AUTHENTICATION; }
    @Override public String getSummary() {
        return getAction() + (getUser().isBlank() ? "" : " · " + getUser());
    }
}
