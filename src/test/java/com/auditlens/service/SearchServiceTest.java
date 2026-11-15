package com.auditlens.service;

import com.auditlens.model.AuditEvent;
import com.auditlens.model.EventFilter;
import com.auditlens.model.EventOutcome;
import com.auditlens.model.EventType;
import com.auditlens.support.MockEvents;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SearchServiceTest {
    private final SearchService service = new SearchService();
    private List<AuditEvent> events;
    private AuditEvent exec, login, files, nginx, other, conflict;

    @BeforeEach void setUp() {
        events = MockEvents.all();
        exec = events.get(0); login = events.get(1); files = events.get(2);
        nginx = events.get(3); other = events.get(4); conflict = events.get(5);
    }

    private List<AuditEvent> search(String text, EventType type, EventOutcome outcome) {
        return service.search(events, new EventFilter(text, type, outcome));
    }

    @Test void unrestrictedFilterReturnsEveryEventInInputOrderAsSameReferences() {
        var result = service.search(events, EventFilter.all());
        assertEquals(events.size(), result.size());
        for (int i = 0; i < events.size(); i++) assertSame(events.get(i), result.get(i));
    }

    @Test void keywordIsCaseInsensitiveAndTrimmed() {
        assertEquals(List.of(exec), search("  /ETC/Shadow ", null, null));
        assertEquals(List.of(login), search("alice", null, null));
        assertEquals(List.of(login), search("ALICE", null, null));
    }

    @Test void keywordCoversUserUidExecutableCommandPathsSummaryNodeAndRawRecords() {
        assertEquals(List.of(exec), search("uid:1000", null, null), "derived user");
        assertEquals(List.of(exec), search("cat /etc/shadow", null, null), "reconstructed command");
        assertEquals(List.of(files), search("/usr/bin/rm", null, null), "executable");
        assertEquals(List.of(files), search("cache.db", null, null), "first path");
        assertEquals(List.of(files), search("/var/tmp", null, null), "second path");
        assertEquals(List.of(nginx), search("nginx", null, null), "service detail");
        assertEquals(List.of(login), search("10.1.2.3", null, null), "source address");
        assertEquals(List.of(files), search("db-02", null, null), "node");
        assertEquals(List.of(other), search("quantumwidget", null, null), "raw record only");
        assertEquals(List.of(other), search("future_record", null, null), "record type");
        assertEquals(List.of(nginx), search("504", null, null), "serial");
        assertEquals(List.of(exec), search("execution activity", null, null), "polymorphic summary");
    }

    @Test void categoryAndOutcomeCombineWithKeywordUsingAnd() {
        assertEquals(List.of(login, conflict), search("", EventType.AUTHENTICATION, null));
        assertEquals(List.of(login), search("", EventType.AUTHENTICATION, EventOutcome.SUCCESS));
        assertEquals(List.of(exec, nginx), search("", null, EventOutcome.FAILURE));
        assertEquals(List.of(nginx), search("web-01", EventType.SYSTEM, EventOutcome.FAILURE));
        assertEquals(List.of(), search("alice", EventType.AUTHENTICATION, EventOutcome.FAILURE));
        assertEquals(List.of(), search("alice", EventType.EXECUTION, null));
    }

    @Test void unknownOutcomeIsSelectableAndAllKeepsUnknownEvents() {
        assertEquals(List.of(other, conflict), search("", null, EventOutcome.UNKNOWN));
        assertEquals(List.of(conflict), search("bob", EventType.AUTHENTICATION, EventOutcome.UNKNOWN));
        assertTrue(search("", null, null).containsAll(List.of(other, conflict)));
    }

    @Test void zeroMatchesReturnsEmptyListAndResetRestoresAll() {
        var narrowed = new EventFilter("no-such-thing", EventType.OTHER, EventOutcome.SUCCESS);
        assertTrue(service.search(events, narrowed).isEmpty());
        assertEquals(events, service.search(events, EventFilter.all()));
    }

    @Test void separatorPreventsMatchesSpanningTwoFields() {
        // "nginx" ends one field and "web-01" starts another; a joined phrase must not match.
        assertTrue(search("nginxweb-01", null, null).isEmpty());
        String text = SearchService.searchableText(nginx);
        assertTrue(text.contains("nginx") && text.contains("web-01"));
    }

    @Test void neverMutatesInputAndResultIsUnmodifiable() {
        var input = new ArrayList<>(events);
        var result = service.search(input, new EventFilter("web-01", null, null));
        assertEquals(events, input);
        assertThrows(UnsupportedOperationException.class, () -> result.add(exec));
    }

    @Test void acceptsAnyCollectionAndPreservesItsIterationOrder() {
        var set = new LinkedHashSet<>(Arrays.asList(conflict, exec, login));
        assertEquals(List.of(conflict, login), service.search(set, new EventFilter("", EventType.AUTHENTICATION, null)));
        assertTrue(service.search(List.of(), EventFilter.all()).isEmpty());
    }

    @Test void rejectsNullCollectionsFiltersAndEvents() {
        assertThrows(NullPointerException.class, () -> service.search(null, EventFilter.all()));
        assertThrows(NullPointerException.class, () -> service.search(events, null));
        assertThrows(NullPointerException.class, () -> service.search(Arrays.asList(exec, null), EventFilter.all()));
    }

    @Test void singleEventMatchesAgreesWithSearch() {
        var filter = new EventFilter("web-01", null, EventOutcome.FAILURE);
        for (var event : events)
            assertEquals(service.search(List.of(event), filter).size() == 1, service.matches(event, filter));
    }
}
