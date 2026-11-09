package com.auditlens.api;

import com.auditlens.model.AuditEvent;
import java.util.List;
import java.util.Objects;

/** Completed, immutable import prepared by a worker; rows are derived from domain events once. */
public final class ImportSession {
    private final String name, source;
    private final List<AuditEvent> domainEvents;
    private final List<EventRow> events;
    private final List<ParseIssue> issues;
    private final int totalLines, ignoredBlankLines, validRecords;
    private final boolean demonstration;

    public ImportSession(String name, String source, List<AuditEvent> domainEvents,
                         List<ParseIssue> issues, int totalLines, int ignoredBlankLines,
                         boolean demonstration) {
        this.name = Objects.requireNonNull(name);
        this.source = Objects.requireNonNull(source);
        this.domainEvents = List.copyOf(domainEvents);
        this.events = this.domainEvents.stream().map(EventRowMapper::from).toList();
        this.issues = List.copyOf(issues);
        if (ignoredBlankLines < 0 || totalLines < 0) throw new IllegalArgumentException("Negative line counts");
        long records = this.domainEvents.stream().mapToLong(e -> e.getRecords().size()).sum();
        if (records + this.issues.size() + ignoredBlankLines != totalLines)
            throw new IllegalArgumentException("Line counts must reconcile");
        this.validRecords = Math.toIntExact(records);
        this.totalLines = totalLines;
        this.ignoredBlankLines = ignoredBlankLines;
        this.demonstration = demonstration;
    }
    public String name() { return name; }
    public String source() { return source; }
    public List<AuditEvent> domainEvents() { return domainEvents; }
    public List<EventRow> events() { return events; }
    public List<ParseIssue> issues() { return issues; }
    public int totalLines() { return totalLines; }
    public int ignoredBlankLines() { return ignoredBlankLines; }
    public boolean demonstration() { return demonstration; }
    public int validRecords() { return validRecords; }
}
