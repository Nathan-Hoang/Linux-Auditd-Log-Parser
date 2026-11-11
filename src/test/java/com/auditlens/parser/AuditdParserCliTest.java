package com.auditlens.parser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class AuditdParserCliTest {
    @TempDir Path temporary;

    @Test void distinguishesUsageFileFailureAndCompletedImportWithDiagnostics() throws Exception {
        var stdout = new ByteArrayOutputStream();
        var stderr = new ByteArrayOutputStream();
        var out = new PrintStream(stdout);
        var err = new PrintStream(stderr);
        assertEquals(2, AuditdParserCli.run(new String[0], out, err));
        assertEquals(1, AuditdParserCli.run(new String[]{temporary.resolve("missing").toString()}, out, err));
        var path = Files.writeString(temporary.resolve("mixed.audit"), "bad\ntype=EOE msg=audit(1:1):\n");
        stdout.reset(); stderr.reset();
        assertEquals(0, AuditdParserCli.run(new String[]{path.toString()}, out, err));
        assertTrue(stdout.toString().contains("Lines: 2 | Valid records: 1 | Malformed: 1 | Blank: 0"));
        assertTrue(stderr.toString().contains("Line 1:"));
    }
}
