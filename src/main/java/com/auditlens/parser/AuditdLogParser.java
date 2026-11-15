package com.auditlens.parser;

import com.auditlens.model.AuditRecord;
import com.auditlens.model.EventKey;
import com.auditlens.model.ParseError;
import com.auditlens.util.AuditFieldParser;
import com.auditlens.util.AuditTimestampParser;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Objects;
import java.util.regex.Pattern;

/** Stateless, JavaFX-free parser; does not assemble events or modify active application data. */
public final class AuditdLogParser implements LogParser {
    private static final Pattern HEADER = Pattern.compile(
        "^(?:node=(\\S+)[ \\t]+)?type=([A-Z0-9_]+)[ \\t]+msg=audit\\(([^():\\s]+):([0-9]+)\\):[ \\t]*(.*)$");
    private final AuditTimestampParser timestamps = new AuditTimestampParser();
    private final AuditFieldParser fields = new AuditFieldParser();

    @Override public ParseResult parse(Path path) throws IOException {
        Objects.requireNonNull(path, "path");
        if (!Files.isRegularFile(path)) throw new IOException("Expected a readable regular log file: " + path);
        var records = new ArrayList<AuditRecord>();
        var errors = new ArrayList<ParseError>();
        int total = 0, blanks = 0;
        // newBufferedReader uses REPORT for malformed/unmappable UTF-8, not replacement characters.
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            while (true) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Audit import interrupted");
                String raw = reader.readLine();
                if (raw == null) break;
                if (total == Integer.MAX_VALUE) throw new IOException("Log exceeds the supported line-number range");
                total++;
                String input = total == 1 && raw.startsWith("\uFEFF") ? raw.substring(1) : raw;
                if (input.isBlank()) { blanks++; continue; }
                try {
                    var header = HEADER.matcher(input);
                    if (!header.matches()) {
                        throw new IllegalArgumentException("Expected [node=host ]type=TYPE msg=audit(seconds[.fraction]:serial): fields");
                    }
                    long serial;
                    try { serial = Long.parseLong(header.group(4)); }
                    catch (NumberFormatException ex) { throw new IllegalArgumentException("Event serial exceeds the nonnegative long range", ex); }
                    var key = new EventKey(header.group(1), timestamps.parse(header.group(3)), serial);
                    records.add(new AuditRecord(header.group(2), key, fields.parseRecord(header.group(2), header.group(5)), raw, total));
                } catch (IllegalArgumentException ex) {
                    errors.add(new ParseError(total, raw, ex.getMessage()));
                }
            }
        }
        return new ParseResult(records, errors, total, blanks);
    }
}
