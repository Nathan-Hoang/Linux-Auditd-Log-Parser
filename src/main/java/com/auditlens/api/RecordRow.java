package com.auditlens.api;

import java.util.Objects;

public record RecordRow(int lineNumber, String type, String rawLine) {
    public RecordRow {
        if (lineNumber < 1) throw new IllegalArgumentException("Line numbers start at one");
        Objects.requireNonNull(type); Objects.requireNonNull(rawLine);
    }
}
