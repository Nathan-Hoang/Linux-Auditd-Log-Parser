package com.auditlens.model;

import java.util.Objects;

/** A recoverable malformed line, not a file access or decoding failure. */
public record ParseError(int lineNumber, String rawLine, String message) {
    public ParseError {
        if (lineNumber < 1) throw new IllegalArgumentException("lineNumber must be positive");
        Objects.requireNonNull(rawLine, "rawLine");
        Objects.requireNonNull(message, "message");
    }

    public int getLineNumber() { return lineNumber; }
    public String getRawLine() { return rawLine; }
    public String getMessage() { return message; }
}
