package com.auditlens.model;

import java.util.Objects;

public final class ParseError {
    private final int lineNumber;
    private final String rawLine;
    private final String message;

    public ParseError(int lineNumber, String rawLine, String message) {
        if (lineNumber < 1) {
            throw new IllegalArgumentException("Line numbers start at one");
        }
        this.lineNumber = lineNumber;
        this.rawLine = Objects.requireNonNull(rawLine, "rawLine");
        this.message = Objects.requireNonNull(message, "message");
    }

    public int getLineNumber() { return lineNumber; }
    public String getRawLine() { return rawLine; }
    public String getMessage() { return message; }
}
