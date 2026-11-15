package com.auditlens.integration;

import com.auditlens.api.EventCategory;
import com.auditlens.api.ImportSession;
import com.auditlens.api.ParseIssue;
import com.auditlens.model.EventOutcome;
import com.auditlens.model.EventType;
import com.auditlens.support.MockEvents;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SessionQueriesTest {
    private final SessionQueries queries = new SessionQueries();

    private ImportSession session() {
        var events = MockEvents.all();
        int records = events.stream().mapToInt(e -> e.getRecords().size()).sum();
        return new ImportSession("mock.log", "unit test", events,
            List.of(new ParseIssue(11, "bad header", "garbage")), records + 1 + 2, 2, false);
    }

    @Test void convertsUiFilterKeepingAllAndUnknownDistinct() {
        var all = SessionQueries.toDomainFilter(new com.auditlens.api.EventFilter(null, null, null));
        assertTrue(all.isUnrestricted());
        var narrowed = SessionQueries.toDomainFilter(new com.auditlens.api.EventFilter(" Root ",
            EventCategory.FILE_SYSTEM, com.auditlens.api.EventOutcome.UNKNOWN));
        assertEquals("Root", narrowed.getSearchText());
        assertEquals(EventType.FILE_SYSTEM, narrowed.getEventType().orElseThrow());
        assertEquals(EventOutcome.UNKNOWN, narrowed.getOutcome().orElseThrow());
        for (var category : EventCategory.values())
            assertEquals(category.name(), SessionQueries.toDomainFilter(
                new com.auditlens.api.EventFilter("", category, null)).getEventType().orElseThrow().name());
    }

    @Test void searchReturnsSessionRowReferencesInDatasetOrder() {
        var session = session();
        var rows = queries.search(session, new com.auditlens.api.EventFilter("web-01", null, null));
        assertEquals(4, rows.size());
        assertSame(session.events().get(0), rows.get(0));
        assertSame(session.events().get(1), rows.get(1));
        assertSame(session.events().get(3), rows.get(2));
        assertSame(session.events().get(5), rows.get(3));
    }

    @Test void statisticsUseEventCountsAndImportMetadata() {
        var stats = queries.statistics(session());
        assertEquals(6, stats.totalEvents());
        assertEquals(10, stats.validRecords());
        assertEquals(1, stats.errors());
        assertEquals(2, stats.categories().get(EventCategory.AUTHENTICATION));
        assertEquals(2, stats.outcomes().get(com.auditlens.api.EventOutcome.UNKNOWN));
        assertEquals(EventCategory.values().length, stats.categories().size());
    }

    @Test void nullSessionIsTheEmptyWorkspace() {
        assertTrue(queries.search(null, new com.auditlens.api.EventFilter("x", null, null)).isEmpty());
        var stats = queries.statistics(null);
        assertEquals(0, stats.totalEvents());
        assertEquals(0, stats.validRecords());
        assertTrue(stats.categories().values().stream().allMatch(v -> v == 0));
    }

    @Test void filteredRepeatedInstancesKeepTheirOwnPresentationRowOccurrences() {
        var originals = MockEvents.all();
        var a = originals.get(0);
        var b = originals.get(1);
        var events = List.of(a, b, a);
        int records = events.stream().mapToInt(e -> e.getRecords().size()).sum();
        var repeated = new ImportSession("repeated.log", "regression", events, List.of(), records, 0, false);
        var rows = queries.search(repeated, new com.auditlens.api.EventFilter("", EventCategory.EXECUTION, null));
        assertEquals(2, rows.size());
        assertSame(repeated.events().get(0), rows.get(0));
        assertSame(repeated.events().get(2), rows.get(1));
    }
}
