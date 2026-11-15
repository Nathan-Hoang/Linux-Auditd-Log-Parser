package com.auditlens.parser;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/** Small demo for Member 2; runs with only the JDK, independently of JavaFX. */
public final class AuditdParserCli {
    private AuditdParserCli() { }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length != 1) {
            err.println("Usage: java -cp target/classes com.auditlens.parser.AuditdParserCli <log-file>");
            return 2;
        }
        try {
            ParseResult result = new AuditdLogParser().parse(Path.of(args[0]));
            out.printf("Lines: %d | Valid records: %d | Malformed: %d | Blank: %d%n",
                result.totalLines(), result.records().size(), result.errors().size(), result.ignoredBlankLines());
            for (var error : result.errors()) {
                err.printf("Line %d: %s%n  %s%n", error.lineNumber(), error.message(), error.rawLine());
            }
            return 0; // A completed import can contain recoverable line diagnostics.
        } catch (IOException | InvalidPathException ex) {
            err.println("Cannot import log: " + ex.getMessage());
            return 1;
        }
    }
}
