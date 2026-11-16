package com.auditlens.model;

import java.util.List;
import java.util.Map;

public final class ExecutionEvent extends AuditEvent {
    private final String commandLine;
    private final String uid;
    private final String auditUid;
    public ExecutionEvent(List<AuditRecord> records, EventOutcome outcome, String user,
                          String executable, Map<String, String> details) {
        super(records, outcome, user, executable, details);
        commandLine = getDetails().getOrDefault("Command", "");
        uid = getDetails().getOrDefault("UID", "");
        auditUid = getDetails().getOrDefault("Audit UID", "");
    }

    public ExecutionEvent(EventKey key, List<AuditRecord> records, EventOutcome outcome,
                          String executable, String commandLine, String uid, String auditUid) {
        this(checkedRecords(key, records), outcome, uidUser(uid), executable,
            modelDetails(records, "Executable", executable, "Command", commandLine, "UID", uid, "Audit UID", auditUid));
    }
    public String getCommandLine() { return commandLine; }
    public String getUid() { return uid; }
    public String getAuditUid() { return auditUid; }
    @Override public EventType getEventType() { return EventType.EXECUTION; }
    @Override public String getSummary() {
        return "Execution activity" + (getExecutable().isBlank() ? "" : " · " + getExecutable());
    }
}
