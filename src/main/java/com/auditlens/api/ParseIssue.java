package com.auditlens.api;

import java.util.Objects;

public record ParseIssue(int lineNumber, String reason, String rawLine) {
    public ParseIssue {
        if (lineNumber < 1) throw new IllegalArgumentException("Line numbers start at one");
        Objects.requireNonNull(reason); Objects.requireNonNull(rawLine);
    }
}
