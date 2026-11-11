package com.auditlens.parser;

import java.io.IOException;
import java.nio.file.Path;

/** Reads a local raw Auditd UTF-8 file. Individual bad lines are returned as diagnostics. */
public interface LogParser {
    ParseResult parse(Path path) throws IOException;
}
