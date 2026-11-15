package com.auditlens.demo;

import com.auditlens.api.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PreviewAnalysisGatewayTest {
    private final PreviewAnalysisGateway gateway = new PreviewAnalysisGateway();
    @TempDir Path temporary;

    @Test void largeDemoExceedsTwoMiBAndKeepsIndependentEventsAndLineAccounting() throws Exception {
        var path = Path.of("samples/demo-audit-large.log");
        assertTrue(Files.size(path) >= 2L * 1024 * 1024);
        var session = gateway.load(path, p -> { });
        var stats = gateway.statistics(session);
        assertEquals(21_760, session.totalLines());
        assertEquals(20_736, session.validRecords());
        assertEquals(768, session.issues().size());
        assertEquals(256, session.ignoredBlankLines());
        assertEquals(8_192, session.events().size());
        assertEquals(8_192, session.events().stream().map(EventRow::key).distinct().count());
        assertEquals(3_072, stats.categories().get(EventCategory.EXECUTION));
        assertEquals(2_048, stats.categories().get(EventCategory.AUTHENTICATION));
        assertEquals(1_536, stats.categories().get(EventCategory.FILE_SYSTEM));
        assertEquals(768, stats.categories().get(EventCategory.SYSTEM));
        assertEquals(768, stats.categories().get(EventCategory.OTHER));
        assertEquals(5_888, stats.outcomes().get(EventOutcome.SUCCESS));
        assertEquals(1_280, stats.outcomes().get(EventOutcome.FAILURE));
        assertEquals(1_024, stats.outcomes().get(EventOutcome.UNKNOWN));
    }

    @Test void bundledDemoHasReconciledIndependentReferenceCounts() throws Exception {
        var session = gateway.demo(p -> { });
        var stats = gateway.statistics(session);
        assertEquals(85, session.totalLines()); assertEquals(81, session.validRecords());
        assertEquals(3, session.issues().size()); assertEquals(1, session.ignoredBlankLines());
        assertEquals(32, stats.totalEvents());
        assertEquals(12, stats.categories().get(EventCategory.EXECUTION));
        assertEquals(8, stats.categories().get(EventCategory.AUTHENTICATION));
        assertEquals(6, stats.categories().get(EventCategory.FILE_SYSTEM));
        assertEquals(3, stats.categories().get(EventCategory.SYSTEM));
        assertEquals(3, stats.categories().get(EventCategory.OTHER));
        assertEquals(23, stats.outcomes().get(EventOutcome.SUCCESS));
        assertEquals(5, stats.outcomes().get(EventOutcome.FAILURE));
        assertEquals(4, stats.outcomes().get(EventOutcome.UNKNOWN));
        assertEquals(32, stats.categories().values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(32, stats.outcomes().values().stream().mapToInt(Integer::intValue).sum());
    }

    @Test void reconstructsInterleavedRecordsWithCompositeKeysAndExecutionPrecedence() throws Exception {
        var session = gateway.load(Path.of("samples/grouping.log"), p -> { });
        assertEquals(3, session.events().size());
        var execution = session.events().stream().filter(e -> e.category() == EventCategory.EXECUTION).findFirst().orElseThrow();
        assertEquals(3, execution.records().size());
        assertEquals(List.of(1, 3, 5), execution.records().stream().map(RecordRow::lineNumber).toList());
        assertEquals("host-a", execution.key().node());
        assertEquals("id", execution.fields().get("Command"));
    }

    @Test void searchCombinesKeywordCategoryAndOutcomeWithoutChangingDataset() throws Exception {
        var session = gateway.demo(p -> { });
        var result = gateway.search(session.events(), new EventFilter("  SHADOW  ", EventCategory.EXECUTION, EventOutcome.FAILURE));
        assertEquals(1, result.size()); assertEquals(429L, result.getFirst().key().serial());
        assertEquals(32, session.events().size());
        assertEquals(4, gateway.search(session.events(), new EventFilter("", null, EventOutcome.UNKNOWN)).size());
        assertEquals(32, gateway.search(session.events(), new EventFilter("", null, null)).size());
        assertTrue(gateway.search(session.events(), new EventFilter("no-such-event", null, null)).isEmpty());
    }

    @Test void preservesMultiplePathsUnknownTypesAndRawHexWithoutGuessing() throws Exception {
        var session = gateway.demo(p -> { });
        var file = session.events().stream().filter(e -> e.key().serial() == 444).findFirst().orElseThrow();
        assertEquals("/tmp/session.tmp\n/tmp/session.previous", file.fields().get("Paths"));
        var unfamiliar = session.events().getLast();
        assertEquals(EventCategory.OTHER, unfamiliar.category());
        assertTrue(unfamiliar.rawText().contains("FUTURE_RECORD"));
        assertTrue(session.events().stream().anyMatch(e -> e.rawText().contains("2F7573722F62696E2F6964")));
        assertThrows(UnsupportedOperationException.class, () -> session.events().clear());
        assertThrows(UnsupportedOperationException.class, () -> file.fields().clear());
    }

    @Test void emptyMalformedAndMissingFilesHaveDistinctResults() throws Exception {
        var empty = gateway.load(Path.of("samples/empty.log"), p -> { });
        assertTrue(empty.events().isEmpty()); assertTrue(empty.issues().isEmpty());
        var malformed = gateway.load(Path.of("samples/malformed.log"), p -> { });
        assertTrue(malformed.events().isEmpty()); assertEquals(2, malformed.issues().size());
        assertEquals(1, malformed.issues().getFirst().lineNumber());
        assertThrows(java.io.IOException.class, () -> gateway.load(temporary.resolve("missing.log"), p -> { }));
    }

    @Test void conflictingExplicitResultsStayUnknown() throws Exception {
        var path = temporary.resolve("conflict.log");
        Files.writeString(path, """
            type=USER_AUTH msg=audit(1792483200.123:7): res=success
            type=USER_LOGIN msg=audit(1792483200.123:7): res=failed
            """);
        var event = gateway.load(path, p -> { }).events().getFirst();
        assertEquals(EventOutcome.UNKNOWN, event.outcome()); assertTrue(event.fields().containsKey("Outcome note"));
    }
}
