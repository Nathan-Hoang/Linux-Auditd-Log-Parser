package com.auditlens.model;

import java.util.List;
import java.util.Map;

public final class FileSystemEvent extends AuditEvent {
    private final List<String> paths;
    private final String operation;
    public FileSystemEvent(List<AuditRecord> records, EventOutcome outcome, String user,
                           String executable, Map<String, String> details, List<String> paths) {
        super(records, outcome, user, executable, details);
        this.paths = List.copyOf(paths);
        operation = getDetails().getOrDefault("Operation", "");
    }

    public FileSystemEvent(EventKey key, List<AuditRecord> records, EventOutcome outcome,
                           List<String> paths, String operation) {
        this(checkedRecords(key, records), outcome, "", "",
            modelDetails(records, "Paths", String.join("\n", paths), "Operation", operation), paths);
    }
    public List<String> getPaths() { return paths; }
    /** Only explicitly supplied operations are exposed; none are guessed from syscall numbers. */
    public String getOperation() { return operation; }
    @Override public EventType getEventType() { return EventType.FILE_SYSTEM; }
    @Override public String getSummary() {
        return "File-related activity" + (paths.isEmpty() ? "" : " · " + paths.getFirst());
    }
}
