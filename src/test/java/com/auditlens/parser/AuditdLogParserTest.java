package com.auditlens.parser;

import com.auditlens.model.AuditRecord;
import com.auditlens.model.EventKey;
import com.auditlens.model.ParseError;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.MalformedInputException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AuditdLogParserTest {
    private final LogParser parser = new AuditdLogParser();
    @TempDir Path temporary;

    private Path log(String text) throws IOException {
        return Files.writeString(temporary.resolve("audit.log"), text);
    }

    @Test void mixedFixturePreservesEvidenceAndContinuesAfterBadLines() throws Exception {
        var source = Path.of(getClass().getResource("/parser/mixed.audit").toURI());
        var result = parser.parse(source);
        assertEquals(8, result.totalLines());
        assertEquals(5, result.records().size());
        assertEquals(1, result.ignoredBlankLines());
        assertEquals(List.of(4, 6), result.errors().stream().map(ParseError::lineNumber).toList());
        assertEquals(List.of(1, 2, 5, 7, 8), result.records().stream().map(AuditRecord::lineNumber).toList());
        assertTrue(result.hasErrors());
        assertEquals(Instant.ofEpochSecond(1792483200, 123456789), result.records().getFirst().key().timestamp());
        assertEquals("host-a", result.records().getFirst().key().node());
        assertEquals("", result.records().get(1).key().node());
        assertEquals("alice smith", result.records().get(1).getField("acct"));
        assertEquals("FUTURE_RECORD", result.records().get(2).recordType());
        assertEquals("/tmp/hello world", result.records().get(3).getField("name"));
        assertEquals("2F746D70", result.records().get(3).getField("rawhex"));
        assertTrue(result.records().getLast().fields().isEmpty());
        var raw = Files.readAllLines(source);
        result.records().forEach(r -> assertEquals(raw.get(r.lineNumber() - 1), r.rawLine()));
        result.errors().forEach(e -> assertEquals(raw.get(e.lineNumber() - 1), e.rawLine()));
    }

    @Test void bomCrLfUnicodeAndTrailingNewlineKeepPhysicalLineNumbers() throws Exception {
        String raw = "\uFEFFtype=PATH msg=audit(1.000000001:1): name=\"/tmp/tiếng Việt\"";
        var result = parser.parse(log(raw + "\r\n\t \r\ntype=9999 msg=audit(1:2): x=1\r\n"));
        assertEquals(3, result.totalLines());
        assertEquals(1, result.ignoredBlankLines());
        assertEquals(raw, result.records().getFirst().rawLine());
        assertEquals("/tmp/tiếng Việt", result.records().getFirst().getField("name"));
        assertEquals("9999", result.records().getLast().recordType());
        assertEquals(3, result.records().getLast().lineNumber());
    }

    @Test void emptyWhitespaceAndMalformedFilesHaveDifferentSnapshots() throws Exception {
        var empty = parser.parse(log(""));
        assertEquals(0, empty.totalLines());
        assertFalse(empty.hasErrors());
        assertTrue(empty.records().isEmpty());
        var blank = parser.parse(log("\n \n\t"));
        assertEquals(3, blank.totalLines());
        assertEquals(3, blank.ignoredBlankLines());
        var malformed = parser.parse(log("garbage\ntype=EXECVE msg=audit(bad:1): a0=x\n"));
        assertEquals(2, malformed.errors().size());
        assertTrue(malformed.records().isEmpty());
    }

    @Test void missingDirectoryAndInvalidUtf8AreFileFailures() throws Exception {
        assertThrows(IOException.class, () -> parser.parse(temporary.resolve("missing.log")));
        assertThrows(IOException.class, () -> parser.parse(temporary));
        var path = temporary.resolve("bad-encoding.log");
        Files.write(path, new byte[]{(byte) 0xC3, (byte) 0x28});
        assertThrows(MalformedInputException.class, () -> parser.parse(path));
    }

    @Test void invalidHeaderTimeSerialAndQuotedFieldsProduceDiagnosticsThenResume() throws Exception {
        var result = parser.parse(log("""
            type=SYSCALL msg=audit(1.1234567890:1): uid=0
            type=SYSCALL msg=audit(9223372036854775807.0:1): uid=0
            type=SYSCALL msg=audit(1.0:9223372036854775808): uid=0
            type=SYSCALL msg=audit(1.0:-1): uid=0
            Nov 11 host audit: type=SYSCALL msg=audit(1.0:1): uid=0
            type=EXECVE msg=audit(1.0:1): a0="unterminated
            type=SYSCALL msg=audit(1.0:1): uid=
            type=PATH msg=audit(1.0:1): name="ok"junk
            type=EOE msg=audit(1:9223372036854775807):
            """));
        assertEquals(8, result.errors().size());
        assertEquals(1, result.records().size());
        assertEquals(9, result.records().getFirst().lineNumber());
        assertEquals(Long.MAX_VALUE, result.records().getFirst().key().serial());
        assertTrue(result.errors().stream().allMatch(e -> !e.message().isBlank()));
    }

    @Test void keepsSourceOrderDuplicateLinesAndFullCompositeKey() throws Exception {
        String first = "node=a type=PATH msg=audit(2.1:42): name=x\n";
        var result = parser.parse(log(first
            + "node=b type=PATH msg=audit(2.1:42): name=y\n"
            + "node=a type=PATH msg=audit(3.1:42): name=z\n" + first));
        assertEquals(4, result.records().size());
        assertEquals(3, result.records().stream().map(AuditRecord::key).distinct().count());
        assertEquals(result.records().getFirst().key(), result.records().getLast().key());
        assertEquals(List.of(1, 2, 3, 4), result.records().stream().map(AuditRecord::lineNumber).toList());
    }

    @Test void resultsAndInputCollectionsCannotMutateRecords() {
        var fields = new LinkedHashMap<String, String>();
        fields.put("uid", "0");
        var record = new AuditRecord("SYSCALL", new EventKey(null, Instant.EPOCH, 1), fields, "raw", 1);
        var records = new ArrayList<>(List.of(record));
        var errors = new ArrayList<ParseError>();
        var result = new ParseResult(records, errors, 1, 0);
        fields.clear(); records.clear(); errors.add(new ParseError(2, "bad", "bad"));
        assertEquals("0", result.records().getFirst().getField("uid"));
        assertNull(record.getField("absent"));
        assertThrows(UnsupportedOperationException.class, () -> result.records().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.errors().clear());
        assertThrows(UnsupportedOperationException.class, () -> record.fields().clear());
        assertThrows(IllegalArgumentException.class, () -> new ParseResult(List.of(record), List.of(), 0, 0));
    }

    @Test void demoAndLargeFixturesHaveExactRecordAccounting() throws Exception {
        var small = parser.parse(Path.of("samples/demo-audit.log"));
        assertEquals(85, small.totalLines());
        assertEquals(81, small.records().size());
        assertEquals(3, small.errors().size());
        assertEquals(1, small.ignoredBlankLines());
        var large = parser.parse(Path.of("samples/demo-audit-large.log"));
        assertEquals(21760, large.totalLines());
        assertEquals(20736, large.records().size());
        assertEquals(768, large.errors().size());
        assertEquals(256, large.ignoredBlankLines());
    }

    @Test void interruptionIsAFileLevelFailureAndDoesNotClearTheFlag() throws Exception {
        var source = log("type=EOE msg=audit(1:1):\n");
        Thread.currentThread().interrupt();
        try {
            assertThrows(InterruptedIOException.class, () -> parser.parse(source));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
    }
}
