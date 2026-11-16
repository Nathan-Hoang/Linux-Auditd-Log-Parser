package com.auditlens.parser;

import java.io.IOException;
import java.nio.file.Path;

public interface LogParser {
    ParseResult parse(Path path) throws IOException;
}
