package com.auditlens.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EventSummaryTest {
    private static final EventKey KEY = new EventKey("host", Instant.EPOCH, 1);
    private static final AuditRecord RECORD = new AuditRecord("TEST", KEY, Map.of(), "raw", 1);

    @Test
    void eachConcreteSubtypeProvidesItsOwnSummaryAndType() {
        ExecutionEvent execEvent = new ExecutionEvent(
            KEY, List.of(RECORD), EventOutcome.SUCCESS, "/usr/bin/id", null, "1000", "1000");
        AuthenticationEvent authEvent = new AuthenticationEvent(
            KEY, List.of(RECORD), EventOutcome.FAILURE, "alice", null, null);
        FileSystemEvent fsEvent = new FileSystemEvent(
            KEY, List.of(RECORD), EventOutcome.UNKNOWN, List.of("/tmp/file"), null);
        SystemEvent sysEvent = new SystemEvent(
            KEY, List.of(RECORD), EventOutcome.SUCCESS, "SERVICE_START", "demo.service");
        GenericAuditEvent genericEvent = new GenericAuditEvent(
            KEY, List.of(RECORD), EventOutcome.UNKNOWN);

        List<AuditEvent> events = List.of(execEvent, authEvent, fsEvent, sysEvent, genericEvent);
        List<String> summaries = events.stream().map(AuditEvent::getSummary).toList();

        assertEquals(List.of(
            "Execution activity · /usr/bin/id",
            "Authentication-related activity · alice",
            "File-related activity · /tmp/file",
            "SERVICE_START · demo.service",
            "Audit record · TEST"
        ), summaries);
        assertEquals(List.of(
            EventType.EXECUTION,
            EventType.AUTHENTICATION,
            EventType.FILE_SYSTEM,
            EventType.SYSTEM,
            EventType.OTHER
        ), events.stream().map(AuditEvent::getEventType).toList());
        assertEquals("uid:1000", execEvent.getUser());
        assertEquals("alice", authEvent.getUser());
        assertTrue(summaries.stream().allMatch(summary -> !summary.isBlank()));
    }
}
