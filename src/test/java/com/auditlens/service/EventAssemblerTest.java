package com.auditlens.service;

import com.auditlens.model.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.CancellationException;
import static com.auditlens.support.EventFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class EventAssemblerTest {
    private final EventAssembler assembler = new EventAssembler(new EventClassifier());

    @Test void interleavedRecordsAndReusedSerialsRemainSeparateWithOriginalOrder() {
        var otherNode = new EventKey("host-b", KEY.timestamp(), KEY.serial());
        var otherTime = new EventKey(KEY.node(), KEY.timestamp().plusNanos(1), KEY.serial());
        var a = record("SYSCALL", 1, Map.of("success", "yes"));
        var b = record(otherNode, "PATH", 2, Map.of("name", "/b"));
        var c = record("EXECVE", 3, Map.of("a0", "id"));
        var d = record(otherTime, "PATH", 4, Map.of("name", "/c"));
        var e = record("PATH", 5, Map.of("name", "/usr/bin/id"));
        var original = List.of(a, b, c, d, e);
        var input = new ArrayList<>(original);
        var events = assembler.assemble(input);
        assertEquals(List.of(KEY, otherNode, otherTime), events.stream().map(AuditEvent::getKey).toList());
        assertInstanceOf(ExecutionEvent.class, events.getFirst());
        assertEquals(List.of(a, c, e), events.getFirst().getRecords());
        assertSame(a, events.getFirst().getRecords().getFirst());
        assertEquals(5, events.stream().mapToInt(x -> x.getRecords().size()).sum());
        assertEquals(original, input);
    }

    @Test void eventOrderUsesTimestampThenSerialThenNodeRatherThanEncounterOrder() {
        var later = new EventKey("", KEY.timestamp().plusSeconds(1), 0);
        var serial8 = new EventKey("a", KEY.timestamp(), 8);
        var nodeZ = new EventKey("z", KEY.timestamp(), 7);
        var nodeA = new EventKey("a", KEY.timestamp(), 7);
        var input = List.of(record(later, "FUTURE", 1, Map.of()), record(serial8, "FUTURE", 2, Map.of()),
            record(nodeZ, "FUTURE", 3, Map.of()), record(nodeA, "FUTURE", 4, Map.of()));
        var expected = List.of(nodeA, nodeZ, serial8, later);
        assertEquals(expected, assembler.assemble(input).stream().map(AuditEvent::getKey).toList());
        var reverse = new ArrayList<>(input); Collections.reverse(reverse);
        assertEquals(expected, assembler.assemble(reverse).stream().map(AuditEvent::getKey).toList());
    }

    @Test void missingNodeHasValueIdentityAndDuplicateEvidenceIsNotRemoved() {
        var absent = new EventKey(null, KEY.timestamp(), 7);
        var empty = new EventKey("", KEY.timestamp(), 7);
        assertEquals(absent, empty); assertEquals(absent.hashCode(), empty.hashCode());
        var a = record(absent, "PATH", 1, Map.of("name", "/tmp/a"));
        var duplicate = new AuditRecord("PATH", empty, a.fields(), a.rawLine(), 2);
        var events = assembler.assemble(List.of(a, duplicate));
        assertEquals(1, events.size());
        assertEquals(List.of(a, duplicate), events.getFirst().getRecords());
        assertEquals(List.of("/tmp/a", "/tmp/a"), ((FileSystemEvent) events.getFirst()).getPaths());
    }

    @Test void emptyAndTruncatedInputRemainInspectable() {
        assertTrue(assembler.assemble(List.of()).isEmpty());
        var path = record("PATH", 12, Map.of());
        var event = assembler.assemble(List.of(path)).getFirst();
        assertInstanceOf(FileSystemEvent.class, event);
        assertEquals(List.of(path), event.getRecords());
        assertEquals(EventOutcome.UNKNOWN, event.getOutcome());
        assertEquals("", ((FileSystemEvent) event).getOperation());
    }

    @Test void rejectsNullAndDoesNotExposeMutableOutput() {
        assertThrows(NullPointerException.class, () -> assembler.assemble(null));
        assertThrows(NullPointerException.class, () -> assembler.assemble(Arrays.asList(record("PATH", 1, Map.of()), null)));
        var events = assembler.assemble(List.of(record("PATH", 1, Map.of())));
        assertThrows(UnsupportedOperationException.class, events::clear);
    }

    @Test void interruptionAbortsWithoutClearingInterruptFlag() {
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> assembler.assemble(List.of(record("PATH", 1, Map.of()))));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
    }
}
