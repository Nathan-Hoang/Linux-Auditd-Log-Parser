package com.auditlens.integration;

import com.auditlens.api.EventRowMapper;
import com.auditlens.api.ImportSession;
import com.auditlens.demo.MockEventFactory;
import com.auditlens.model.*;
import com.auditlens.service.SearchService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DomainModelIntegrationTest {
    private static final EventKey KEY = new EventKey("host", Instant.EPOCH, 1);
    private static final AuditRecord RECORD = new AuditRecord("TEST", KEY, Map.of(), "original evidence", 1);

    @Test void memberOneMockObjectsReachCurrentRowsQueriesAndStatistics() {
        var events = MockEventFactory.createEvents();
        var session = new ImportSession("mock", "domain objects", events, List.of(), 5, 0, true);
        var queries = new SessionQueries();
        assertEquals(5, session.events().size());
        assertEquals("id -u", session.events().get(0).fields().get("Command"));
        assertEquals("uid:1000", session.events().get(0).user());
        assertEquals("192.0.2.10", session.events().get(1).fields().get("Source address"));
        assertEquals(1, queries.search(session, new com.auditlens.api.EventFilter("ID -U", null, null)).size());
        assertEquals(1, queries.search(session, new com.auditlens.api.EventFilter("tty1", null, null)).size());
        assertEquals(1, queries.search(session, new com.auditlens.api.EventFilter("/var/tmp/auditlens-demo", null, null)).size());
        var stats = queries.statistics(session);
        assertEquals(5, stats.totalEvents());
        assertEquals(2, stats.outcomes().get(com.auditlens.api.EventOutcome.SUCCESS));
        assertEquals(1, stats.outcomes().get(com.auditlens.api.EventOutcome.FAILURE));
        assertEquals(2, stats.outcomes().get(com.auditlens.api.EventOutcome.UNKNOWN));
        assertTrue(stats.categories().values().stream().allMatch(n -> n == 1));
    }

    @Test void explicitKeyConstructorsRejectMismatchForEverySubtype() {
        var wrong = new EventKey("other", Instant.EPOCH, 1);
        var records = List.of(RECORD);
        assertThrows(IllegalArgumentException.class, () -> new ExecutionEvent(wrong, records, EventOutcome.UNKNOWN, "", "", "", ""));
        assertThrows(IllegalArgumentException.class, () -> new AuthenticationEvent(wrong, records, EventOutcome.UNKNOWN, "", "", ""));
        assertThrows(IllegalArgumentException.class, () -> new FileSystemEvent(wrong, records, EventOutcome.UNKNOWN, List.of(), null));
        assertThrows(IllegalArgumentException.class, () -> new SystemEvent(wrong, records, EventOutcome.UNKNOWN, "", ""));
        assertThrows(IllegalArgumentException.class, () -> new GenericAuditEvent(wrong, records, EventOutcome.UNKNOWN));
        assertThrows(IllegalArgumentException.class, () -> new EventKey("host", Instant.EPOCH, -1));
        assertEquals(RECORD.recordType(), RECORD.getRecordType());
        assertEquals(RECORD.lineNumber(), RECORD.getLineNumber());
        assertEquals(RECORD.rawLine(), RECORD.getRawLine());
    }

    @Test void typedPathsOperationAndPresentationDetailsRemainImmutableAndConsistent() {
        var paths = new ArrayList<>(List.of("/tmp/one", "/tmp/two"));
        var records = new ArrayList<>(List.of(RECORD));
        var file = new FileSystemEvent(KEY, records, EventOutcome.UNKNOWN, paths, "explicit operation");
        paths.clear(); records.clear();
        assertEquals(List.of("/tmp/one", "/tmp/two"), file.getPaths());
        assertEquals("explicit operation", file.getOperation());
        assertEquals("explicit operation", file.getDetails().get("Operation"));
        assertEquals("/tmp/one\n/tmp/two", EventRowMapper.from(file).fields().get("Paths"));
        assertSame(RECORD, file.getRecords().getFirst());
        assertThrows(UnsupportedOperationException.class, () -> file.getPaths().clear());
        assertThrows(UnsupportedOperationException.class, () -> file.getDetails().clear());
        assertEquals("", new FileSystemEvent(KEY, List.of(RECORD), EventOutcome.UNKNOWN, List.of(), null).getOperation());
    }

    @Test void missingOptionalValuesProduceSafeUnknownPresentationValues() {
        var event = new ExecutionEvent(KEY, List.of(RECORD), EventOutcome.UNKNOWN, null, null, null, null);
        var row = EventRowMapper.from(event);
        assertEquals("Unknown", row.user());
        assertEquals("Unknown", row.process());
        assertEquals("", event.getCommandLine());
        assertEquals("", event.getUid());
        assertEquals("", event.getAuditUid());
        assertEquals("original evidence", row.records().getFirst().rawLine());
    }

    @Test void executionSummariesDoNotAssertSuccessAndTypedCommandsAreSearchable() {
        for (var outcome : EventOutcome.values()) {
            var event = new ExecutionEvent(KEY, List.of(RECORD), outcome, "/usr/bin/echo", "echo hello", "1000", "1000");
            assertEquals("Execution activity · /usr/bin/echo", event.getSummary());
            assertEquals(outcome, event.getOutcome());
            assertEquals(List.of(event), new SearchService().search(List.of(event), new EventFilter(" ECHO HELLO ", null, outcome)));
        }
    }
}
