package com.auditlens.util;

import java.time.DateTimeException;
import java.time.Instant;
import java.util.regex.Pattern;

/** Parses decimal epoch seconds exactly; never converts through double or milliseconds. */
public final class AuditTimestampParser {
    private static final Pattern TIMESTAMP = Pattern.compile("([0-9]+)(?:\\.([0-9]{1,9}))?");

    public Instant parse(String text) {
        var match = TIMESTAMP.matcher(text);
        if (!match.matches()) {
            throw new IllegalArgumentException("Expected epoch seconds with an optional 1-9 digit fraction");
        }
        try {
            long seconds = Long.parseLong(match.group(1));
            String fraction = match.group(2);
            int nanos = fraction == null ? 0 : Integer.parseInt((fraction + "000000000").substring(0, 9));
            return Instant.ofEpochSecond(seconds, nanos);
        } catch (NumberFormatException | DateTimeException ex) {
            throw new IllegalArgumentException("Audit timestamp is outside the supported Instant range", ex);
        }
    }
}
