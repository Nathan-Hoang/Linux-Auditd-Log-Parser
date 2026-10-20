package com.auditlens.api;

import java.util.List;
import java.util.Objects;

public record ImportSession(String name, String source, List<EventRow> events,
                            List<ParseIssue> issues, int totalLines, int ignoredBlankLines,
                            boolean demonstration) {
    public ImportSession {
        Objects.requireNonNull(name); Objects.requireNonNull(source);
        events = List.copyOf(events); issues = List.copyOf(issues);
        if (ignoredBlankLines < 0 || totalLines < 0) throw new IllegalArgumentException("Negative line counts");
        long records = events.stream().mapToLong(e -> e.records().size()).sum();
        if (records + issues.size() + ignoredBlankLines != totalLines)
            throw new IllegalArgumentException("Line counts must reconcile");
    }
    public int validRecords() { return events.stream().mapToInt(e -> e.records().size()).sum(); }
}
