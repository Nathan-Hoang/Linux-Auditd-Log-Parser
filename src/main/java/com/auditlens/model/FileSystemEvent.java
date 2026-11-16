package com.auditlens.model;

import java.util.List;

public final class FileSystemEvent extends AuditEvent {
    private final List<String> paths;
    private final String operation;

    public FileSystemEvent(EventKey key, List<AuditRecord> records, EventOutcome outcome,
                           List<String> paths, String operation) {
        super(key, records, outcome);
        this.paths = List.copyOf(paths);
        this.operation = operation;
    }

    @Override public EventType getEventType() { return EventType.FILE_SYSTEM; }
    public List<String> getPaths() { return paths; }
    public String getOperation() { return operation; }

    @Override public String getSummary() {
        if (operation != null && !operation.isBlank()) {
            return paths.isEmpty() ? "File system activity: " + operation
                : operation + " " + String.join(", ", paths);
        }
        return paths.isEmpty() ? "File-related activity"
            : "File-related activity: " + String.join(", ", paths);
    }
}
