package com.auditlens.parser;

import com.auditlens.model.AuditRecord;
import com.auditlens.model.ParseError;

import java.util.List;
import java.util.Objects;

public final class ParseResult {
    private final List<AuditRecord> records;
    private final List<ParseError> errors;
    private final int totalLines;
    private final int ignoredBlankLines;

    public ParseResult(List<AuditRecord> records, List<ParseError> errors,
                       int totalLines, int ignoredBlankLines) {
        this.records = List.copyOf(Objects.requireNonNull(records, "records"));
        this.errors = List.copyOf(Objects.requireNonNull(errors, "errors"));
        if (totalLines < 0 || ignoredBlankLines < 0 || ignoredBlankLines > totalLines) {
            throw new IllegalArgumentException("Invalid line counts");
        }
        if ((long) this.records.size() + this.errors.size() + ignoredBlankLines != totalLines) {
            throw new IllegalArgumentException("Line counts must reconcile");
        }
        this.totalLines = totalLines;
        this.ignoredBlankLines = ignoredBlankLines;
    }

    public List<AuditRecord> getRecords() { return records; }
    public List<ParseError> getErrors() { return errors; }
    public int getTotalLines() { return totalLines; }
    public int getIgnoredBlankLines() { return ignoredBlankLines; }
    public boolean hasErrors() { return !errors.isEmpty(); }
}
