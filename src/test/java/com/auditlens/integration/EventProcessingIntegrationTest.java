package com.auditlens.integration;

import com.auditlens.api.ImportSession;
import com.auditlens.demo.PreviewAnalysisGateway;
import com.auditlens.model.*;
import com.auditlens.service.EventClassifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static com.auditlens.support.EventFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class EventProcessingIntegrationTest {
    @TempDir Path temporary;
    private final PreviewAnalysisGateway gateway = new PreviewAnalysisGateway();

    @Test void referenceFixturePassesThroughDomainClassesAndOneWayProjectionWithoutLosingEvidence() throws Exception {
        var session = gateway.demo(p -> { });
        assertEquals(32, session.domainEvents().size());
        assertEquals(81, session.domainEvents().stream().mapToInt(e -> e.getRecords().size()).sum());
        var types = new EnumMap<EventType, Long>(EventType.class);
        for (var event : session.domainEvents()) types.merge(event.getEventType(), 1L, Long::sum);
        assertEquals(Map.of(EventType.EXECUTION, 12L, EventType.AUTHENTICATION, 8L,
            EventType.FILE_SYSTEM, 6L, EventType.SYSTEM, 3L, EventType.OTHER, 3L), types);
        assertEquals(5, session.domainEvents().stream().map(Object::getClass).distinct().count());
        for (int i = 0; i < session.domainEvents().size(); i++) {
            var domain = session.domainEvents().get(i); var row = session.events().get(i);
            assertEquals(domain.getKey().node(), row.key().node());
            assertEquals(domain.getKey().timestamp(), row.key().timestamp());
            assertEquals(domain.getKey().serial(), row.key().serial());
            assertEquals(domain.getEventType().name(), row.category().name());
            assertEquals(domain.getOutcome().name(), row.outcome().name());
            assertEquals(domain.getSummary(), row.summary()); assertEquals(domain.getDetails(), row.fields());
            assertEquals(domain.getRecords().stream().map(AuditRecord::rawLine).toList(), row.records().stream().map(r -> r.rawLine()).toList());
            assertEquals(domain.getRecords().stream().map(AuditRecord::lineNumber).toList(), row.records().stream().map(r -> r.lineNumber()).toList());
        }
        assertThrows(UnsupportedOperationException.class, () -> session.domainEvents().clear());
    }

    @Test void previewReaderDoesNotPromoteRepeatedResultsOrUnsupportedNestedScopes() throws Exception {
        var path = temporary.resolve("outcomes.log");
        Files.writeString(path, """
            type=SYSCALL msg=audit(1792483200.123:1): success=yes success=no
            type=USER_AUTH msg=audit(1792483200.123:2): res=success msg='res=failed'
            type=SYSCALL msg=audit(1792483200.123:3): msg='success=yes'
            type=FUTURE_RECORD msg=audit(1792483200.123:4): msg='res=success'
            type=USER_AUTH msg=audit(1792483200.123:5): msg='op=PAM:authentication acct="alice" res=failed'
            type=USER_AUTH msg=audit(1792483200.123:6): msg='res=success res=failed'
            """);
        var session = gateway.load(path, p -> { });
        assertEquals(6, session.validRecords()); assertTrue(session.issues().isEmpty());
        assertEquals(List.of(EventOutcome.UNKNOWN, EventOutcome.UNKNOWN, EventOutcome.UNKNOWN,
            EventOutcome.UNKNOWN, EventOutcome.FAILURE, EventOutcome.UNKNOWN),
            session.domainEvents().stream().map(AuditEvent::getOutcome).toList());
        assertEquals("alice", ((AuthenticationEvent) session.domainEvents().get(4)).getUsername());
        assertTrue(session.events().getFirst().rawText().contains("success=yes success=no"));
    }

    @Test void separateImportsNeverCorrelateIdenticalKeysAcrossFiles() throws Exception {
        var first = temporary.resolve("first.log"); var second = temporary.resolve("second.log");
        Files.writeString(first, "type=EXECVE msg=audit(1792483200.123:7): a0=one\n");
        Files.writeString(second, "type=PATH msg=audit(1792483200.123:7): name=/two\n");
        var a = gateway.load(first, p -> { }); var b = gateway.load(second, p -> { });
        assertEquals(a.domainEvents().getFirst().getKey(), b.domainEvents().getFirst().getKey());
        assertInstanceOf(ExecutionEvent.class, a.domainEvents().getFirst());
        assertInstanceOf(FileSystemEvent.class, b.domainEvents().getFirst());
        assertEquals(1, a.validRecords()); assertEquals(1, b.validRecords());
        assertFalse(b.events().getFirst().rawText().contains("EXECVE"));
    }

    @Test void readerAndAssemblerRetainRawBomDuplicateLinesAndNanoseconds() throws Exception {
        var path = temporary.resolve("evidence.log");
        String raw = "type=FUTURE_RECORD msg=audit(1792483200.123456789:7): opaque=123";
        Files.writeString(path, "\uFEFF" + raw + "\n" + raw + "\n" + raw + "\n");
        var session = gateway.load(path, p -> { });
        assertEquals(1, session.domainEvents().size()); assertEquals(3, session.validRecords());
        var event = session.domainEvents().getFirst();
        assertInstanceOf(GenericAuditEvent.class, event);
        assertEquals(123456789, event.getKey().timestamp().getNano());
        assertEquals(List.of("\uFEFF" + raw, raw, raw), event.getRecords().stream().map(AuditRecord::rawLine).toList());
        assertEquals(List.of(1, 2, 3), event.getRecords().stream().map(AuditRecord::lineNumber).toList());
    }

    @Test void completedSessionCopiesInputsAndRejectsIncorrectLineAccounting() {
        var event = new EventClassifier().classify(List.of(record("PATH", 1, Map.of())));
        var input = new ArrayList<AuditEvent>(List.of(event));
        var session = new ImportSession("test", "source", input, List.of(), 1, 0, false);
        input.clear(); assertEquals(List.of(event), session.domainEvents());
        assertSame(event, session.domainEvents().getFirst()); assertEquals(1, session.events().size());
        assertThrows(IllegalArgumentException.class, () -> new ImportSession("test", "source", List.of(event), List.of(), 2, 0, false));
    }
}
