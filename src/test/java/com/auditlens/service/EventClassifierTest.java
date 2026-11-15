package com.auditlens.service;

import com.auditlens.model.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.*;
import static com.auditlens.support.EventFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class EventClassifierTest {
    private final EventClassifier classifier = new EventClassifier();

    @ParameterizedTest
    @CsvSource({"EXECVE,EXECUTION", "USER_AUTH,AUTHENTICATION", "USER_ACCT,AUTHENTICATION",
        "USER_LOGIN,AUTHENTICATION", "LOGIN,AUTHENTICATION", "SYSTEM_BOOT,SYSTEM", "SYSTEM_SHUTDOWN,SYSTEM",
        "SERVICE_START,SYSTEM", "SERVICE_STOP,SYSTEM", "PATH,FILE_SYSTEM", "CONFIG_CHANGE,OTHER", "FUTURE_RECORD,OTHER"})
    void classifiesEverySupportedTypeAndKeepsUnknownEvidence(String type, EventType expected) {
        var record = record(type, 1, Map.of());
        var event = classifier.classify(List.of(record));
        assertEquals(expected, event.getEventType());
        var classes = Map.of(EventType.EXECUTION, ExecutionEvent.class, EventType.AUTHENTICATION, AuthenticationEvent.class,
            EventType.SYSTEM, SystemEvent.class, EventType.FILE_SYSTEM, FileSystemEvent.class, EventType.OTHER, GenericAuditEvent.class);
        assertEquals(classes.get(expected), event.getClass());
        assertSame(record, event.getRecords().getFirst());
        assertFalse(event.getSummary().isBlank());
        assertEquals(EventOutcome.UNKNOWN, event.getOutcome());
    }

    @ParameterizedTest
    @CsvSource({"EXECVE,USER_AUTH,EXECUTION", "EXECVE,PATH,EXECUTION", "EXECVE,SERVICE_START,EXECUTION",
        "USER_AUTH,SERVICE_START,AUTHENTICATION", "USER_ACCT,PATH,AUTHENTICATION", "SYSTEM_BOOT,PATH,SYSTEM"})
    void precedenceIsIndependentOfRecordOrder(String higher, String lower, EventType expected) {
        var a = record(higher, 1, Map.of()); var b = record(lower, 2, Map.of());
        var unknown = record("FUTURE", 3, Map.of());
        assertEquals(expected, classifier.classify(List.of(b, unknown, a)).getEventType());
        var event = classifier.classify(List.of(a, unknown, b));
        assertEquals(expected, event.getEventType());
        assertEquals(List.of(a, unknown, b), event.getRecords());
    }

    @ParameterizedTest
    @CsvSource({"SYSCALL,success,yes,SUCCESS", "SYSCALL,success,NO,FAILURE", "SYSCALL,success,maybe,UNKNOWN",
        "SYSCALL,res,success,UNKNOWN", "USER_AUTH,res,success,SUCCESS", "USER_LOGIN,res,failed,FAILURE",
        "USER_ACCT,res,failure,FAILURE", "LOGIN,res,SUCCESS,SUCCESS", "SERVICE_START,res,success,SUCCESS",
        "SERVICE_STOP,res,failed,FAILURE", "USER_AUTH,success,yes,UNKNOWN", "PATH,res,failed,UNKNOWN",
        "FUTURE_RECORD,success,no,UNKNOWN", "USER_AUTH,res,yes,UNKNOWN"})
    void outcomeUsesOnlySupportedRecordSpecificFields(String type, String field, String value, EventOutcome expected) {
        assertEquals(expected, classifier.classify(List.of(record(type, 1, Map.of(field, value)))).getOutcome());
    }

    @Test void missingOrUnknownResultsDoNotOverrideExplicitEvidenceButConflictDoes() {
        var yes = record("SYSCALL", 1, Map.of("success", "yes"));
        var unknown = record("USER_AUTH", 2, Map.of("res", "unrecognized"));
        var arbitrary = record("FUTURE", 3, Map.of("res", "failed"));
        assertEquals(EventOutcome.SUCCESS, classifier.classify(List.of(yes, unknown, arbitrary)).getOutcome());
        var no = record("USER_AUTH", 4, Map.of("res", "failed"));
        var conflict = classifier.classify(List.of(yes, no));
        assertEquals(EventOutcome.UNKNOWN, conflict.getOutcome());
        assertTrue(conflict.getDetails().get("Outcome note").contains("Conflicting"));
        var nested = record("SYSCALL", 5, Map.of("msg", "success=yes"));
        assertEquals(EventOutcome.UNKNOWN, classifier.classify(List.of(nested)).getOutcome());
    }

    @Test void executionExtractsScopedFieldsAndAllPathsWithoutGuessingAccountsOrHex() {
        var records = List.of(
            record("FUTURE", 1, Map.of("uid", "fake", "exe", "fake", "a0", "fake")),
            record("SYSCALL", 2, Map.of("success", "no", "uid", "1000", "auid", "1001", "exe", "/bin/cat")),
            record("EXECVE", 3, Map.of("a0", "cat", "a1", "2F6574632F736861646F77")),
            record("PATH", 4, Map.of("name", "/etc/shadow")), record("PATH", 5, Map.of("name", "/tmp/out")),
            record("CWD", 6, Map.of("cwd", "/tmp")));
        var event = assertInstanceOf(ExecutionEvent.class, classifier.classify(records));
        assertEquals("/bin/cat", event.getExecutable()); assertEquals("1000", event.getUid());
        assertEquals("1001", event.getAuditUid()); assertEquals("uid:1000", event.getUser());
        assertEquals("cat 2F6574632F736861646F77", event.getCommandLine());
        assertEquals("/etc/shadow\n/tmp/out", event.getDetails().get("Paths"));
        assertEquals("/tmp", event.getDetails().get("Working directory"));
        assertEquals(records, event.getRecords());
        assertEquals(EventOutcome.FAILURE, event.getOutcome());
        assertFalse(event.getSummary().contains("Executed"));
    }

    @Test void commandArgumentsCanSpanRecordsButMissingAndChunkedArgumentsAreNotInvented() {
        var a = record("EXECVE", 1, Map.of("a0", "echo", "a2", "tail"));
        var b = record("EXECVE", 2, Map.of("a1", "hello world"));
        assertEquals("echo hello world tail", ((ExecutionEvent) classifier.classify(List.of(a, b))).getCommandLine());
        assertEquals("echo", ((ExecutionEvent) classifier.classify(List.of(a))).getCommandLine());
        var chunked = record("EXECVE", 3, Map.of("a0[0]", "part", "a99999999999999999999999", "overflow"));
        assertEquals("", ((ExecutionEvent) classifier.classify(List.of(chunked))).getCommandLine());
        assertEquals(List.of(chunked), classifier.classify(List.of(chunked)).getRecords());
    }

    @Test void authenticationAndSystemRetainSpecificActions() {
        var auth = assertInstanceOf(AuthenticationEvent.class, classifier.classify(List.of(
            record("USER_ACCT", 1, Map.of("acct", "alice", "op", "PAM:accounting", "terminal", "ssh", "addr", "192.0.2.10")))));
        assertEquals("alice", auth.getUsername()); assertEquals("ssh", auth.getTerminal());
        assertEquals("192.0.2.10", auth.getSourceAddress());
        assertTrue(auth.getSummary().contains("USER_ACCT (PAM:accounting)"));
        var system = assertInstanceOf(SystemEvent.class, classifier.classify(List.of(
            record("SERVICE_STOP", 1, Map.of("unit", "sshd", "res", "success")))));
        assertEquals("SERVICE_STOP", system.getAction()); assertEquals("sshd", system.getService());
        assertTrue(system.getSummary().contains("SERVICE_STOP"));
    }

    @Test void rejectsEmptyNullAndMixedKeyGroups() {
        assertThrows(NullPointerException.class, () -> classifier.classify(null));
        assertThrows(NullPointerException.class, () -> classifier.classify(Arrays.asList((AuditRecord) null)));
        assertThrows(IllegalArgumentException.class, () -> classifier.classify(List.of()));
        var a = record("PATH", 1, Map.of());
        var b = record(new EventKey("another", KEY.timestamp(), 7), "PATH", 2, Map.of());
        assertThrows(IllegalArgumentException.class, () -> classifier.classify(List.of(a, b)));
    }

    @Test void recordsEventsFieldsAndPathsAreDefensivelyCopied() {
        var fields = new HashMap<>(Map.of("name", "/tmp/a"));
        var record = record("PATH", 1, fields); fields.clear();
        var records = new ArrayList<>(List.of(record));
        var event = assertInstanceOf(FileSystemEvent.class, classifier.classify(records)); records.clear();
        assertEquals("/tmp/a", event.getPaths().getFirst());
        assertEquals(1, event.getRecords().size());
        assertThrows(UnsupportedOperationException.class, () -> record.fields().clear());
        assertThrows(UnsupportedOperationException.class, () -> event.getRecords().clear());
        assertThrows(UnsupportedOperationException.class, () -> event.getDetails().clear());
        assertThrows(UnsupportedOperationException.class, () -> event.getPaths().clear());
    }
}
