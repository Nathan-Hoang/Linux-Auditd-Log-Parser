package com.auditlens.model;

import java.util.List;
import java.util.Map;

public final class FileSystemEvent extends AuditEvent {
    private final List<String> paths;
    public FileSystemEvent(List<AuditRecord> records, EventOutcome outcome, String user,
                           String executable, Map<String, String> details, List<String> paths) {
        super(records, outcome, user, executable, details);
        this.paths = List.copyOf(paths);
    }
    public List<String> getPaths() { return paths; }
    /** MVP does not infer an operation from PATH or a syscall number. */
    public String getOperation() { return ""; }
    @Override public EventType getEventType() { return EventType.FILE_SYSTEM; }
    @Override public String getSummary() {
        return "File-related activity" + (paths.isEmpty() ? "" : " · " + paths.getFirst());
    }
}
