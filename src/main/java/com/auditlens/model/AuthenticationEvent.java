package com.auditlens.model;

import java.util.List;

public final class AuthenticationEvent extends AuditEvent {
    private final String username;
    private final String terminal;
    private final String sourceAddress;

    public AuthenticationEvent(EventKey key, List<AuditRecord> records, EventOutcome outcome,
                               String username, String terminal, String sourceAddress) {
        super(key, records, outcome);
        this.username = username;
        this.terminal = terminal;
        this.sourceAddress = sourceAddress;
    }

    @Override
    public EventType getEventType() {
        return EventType.AUTHENTICATION;
    }

    @Override
    public String getUser() {
        return username == null || username.isBlank() ? super.getUser() : username;
    }

    public String getUsername() {
        return username;
    }

    public String getTerminal() {
        return terminal;
    }

    public String getSourceAddress() {
        return sourceAddress;
    }

    @Override
    public String getSummary() {
        String action = recordTypes();
        String prefix = (action == null || action.isBlank())
            ? "Authentication activity"
            : "Authentication (" + action + ")";
        if (username != null && !username.isBlank()) {
            return prefix + " for " + username;
        }
        return prefix;
    }
}