package com.auditlens.model;

import java.util.List;

public final class ExecutionEvent extends AuditEvent {
    private final String executable;
    private final String commandLine;
    private final String uid;
    private final String auditUid;

    public ExecutionEvent(EventKey key, List<AuditRecord> records, EventOutcome outcome,
                          String executable, String commandLine, String uid, String auditUid) {
        super(key, records, outcome);
        this.executable = executable;
        this.commandLine = commandLine;
        this.uid = uid;
        this.auditUid = auditUid;
    }

    @Override
    public EventType getEventType() {
        return EventType.EXECUTION;
    }

    @Override
    public String getUser() {
        if (uid != null && !uid.isBlank()) {
            return uid;
        }
        if (auditUid != null && !auditUid.isBlank()) {
            return auditUid;
        }
        return super.getUser();
    }

    @Override
    public String getExecutable() {
        return executable == null || executable.isBlank() ? super.getExecutable() : executable;
    }

    public String getCommandLine() {
        return commandLine;
    }

    public String getUid() {
        return uid;
    }

    public String getAuditUid() {
        return auditUid;
    }

    @Override
    public String getSummary() {
        String program = getExecutable();
        if (program != null && !program.isBlank()) {
            return "Executed " + program;
        }
        if (commandLine != null && !commandLine.isBlank()) {
            return "Executed command: " + commandLine;
        }
        return "Execution event";
    }
}