package com.auditlens.parser;

import com.auditlens.model.AuditRecord;
import com.auditlens.model.ParseError;

import java.util.List;

/** Immutable import snapshot in source order, including duplicate records. */
public record ParseResult(List<AuditRecord> records, List<ParseError> errors,
                          int totalLines, int ignoredBlankLines) {
    public ParseResult {
        records = List.copyOf(records);
        errors = List.copyOf(errors);
        if (totalLines < 0 || ignoredBlankLines < 0
                || (long) records.size() + errors.size() + ignoredBlankLines != totalLines) {
            throw new IllegalArgumentException("Line counts must reconcile");
        }
    }

    public List<AuditRecord> getRecords() { return records; }
    public List<ParseError> getErrors() { return errors; }
    public int getTotalLines() { return totalLines; }
    public int getIgnoredBlankLines() { return ignoredBlankLines; }
    public boolean hasErrors() { return !errors.isEmpty(); }
}
