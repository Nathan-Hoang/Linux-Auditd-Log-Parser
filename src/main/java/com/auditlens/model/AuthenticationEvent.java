package com.auditlens.model;

import java.util.List;
import java.util.Map;

public final class AuthenticationEvent extends AuditEvent {
    private final String username;
    private final String terminal;
    private final String sourceAddress;
    public AuthenticationEvent(List<AuditRecord> records, EventOutcome outcome, String user,
                               String executable, Map<String, String> details) {
        super(records, outcome, user, executable, details);
        username = getDetails().getOrDefault("Account", "");
        terminal = getDetails().getOrDefault("Terminal", "");
        sourceAddress = getDetails().getOrDefault("Source address", "");
    }

    public AuthenticationEvent(EventKey key, List<AuditRecord> records, EventOutcome outcome,
                               String username, String terminal, String sourceAddress) {
        this(checkedRecords(key, records), outcome, username, "",
            modelDetails(records, "Account", username, "Terminal", terminal, "Source address", sourceAddress,
                "Action", records.stream().map(AuditRecord::recordType)
                    .filter(java.util.Set.of("USER_AUTH", "USER_ACCT", "USER_LOGIN", "LOGIN")::contains)
                    .distinct().collect(java.util.stream.Collectors.joining(" · "))));
    }
    public String getUsername() { return username; }
    public String getTerminal() { return terminal; }
    public String getSourceAddress() { return sourceAddress; }
    public String getAction() { return getDetails().getOrDefault("Action", "Authentication-related activity"); }
    @Override public EventType getEventType() { return EventType.AUTHENTICATION; }
    @Override public String getSummary() {
        return getAction() + (getUser().isBlank() ? "" : " · " + getUser());
    }
}
