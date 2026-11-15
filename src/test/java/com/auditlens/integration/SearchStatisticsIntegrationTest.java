package com.auditlens.integration;

import com.auditlens.api.AnalysisGateway;
import com.auditlens.api.EventCategory;
import com.auditlens.api.ImportSession;
import com.auditlens.demo.PreviewAnalysisGateway;
import com.auditlens.model.AuditEvent;
import com.auditlens.model.EventFilter;
import com.auditlens.model.EventOutcome;
import com.auditlens.model.EventType;
import com.auditlens.repository.InMemoryEventRepository;
import com.auditlens.service.SearchService;
import com.auditlens.service.StatisticsService;
import com.auditlens.support.ReferenceDataset;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Member 5 end-to-end checks: reference log → reader → EventAssembler/EventClassifier
 * → SearchService/StatisticsService (AT-01, AT-06, AT-08, AT-10).
 *
 * <p>{@link #gateway()} is the single swap point. It currently uses the preview
 * reader; once Member 2's parser is merged, {@code ParserPipelineIntegrationTest}
 * repeats the same reference checks through {@code AuditdLogParser}.
 */
class SearchStatisticsIntegrationTest {
    private final SearchService search = new SearchService();
    private final StatisticsService statistics = new StatisticsService();
    private final SessionQueries queries = new SessionQueries(search, statistics);

    static AnalysisGateway gateway() { return new PreviewAnalysisGateway(); }

    static ImportSession load(ReferenceDataset dataset) throws Exception {
        return gateway().load(dataset.path, progress -> { });
    }

    // AT-01 / AT-08 --------------------------------------------------------------------

    @Test void everyReferenceDatasetProducesItsExactExpectedCounts() throws Exception {
        for (var dataset : ReferenceDataset.values()) {
            var session = load(dataset);
            String name = dataset.name();
            assertEquals(dataset.lines, session.totalLines(), name + " lines");
            assertEquals(dataset.validRecords, session.validRecords(), name + " valid records");
            assertEquals(dataset.malformed, session.issues().size(), name + " malformed lines");
            assertEquals(dataset.blank, session.ignoredBlankLines(), name + " blank lines");

            var stats = statistics.calculate(session.domainEvents());
            assertEquals(dataset.events, stats.getTotalEvents(), name + " events");
            assertEquals(dataset.types, stats.getTypeCounts(), name + " categories");
            assertEquals(dataset.outcomes, stats.getOutcomeCounts(), name + " outcomes");
            assertEquals(stats.getTotalEvents(), sum(stats.getTypeCounts().values()), name + " category total");
            assertEquals(stats.getTotalEvents(), sum(stats.getOutcomeCounts().values()), name + " outcome total");
        }
    }

    @Test void uiStatisticsAgreeWithDomainStatisticsAndImportMetadata() throws Exception {
        for (var dataset : List.of(ReferenceDataset.MIXED, ReferenceDataset.DEMO)) {
            var session = load(dataset);
            var ui = queries.statistics(session);
            assertEquals(dataset.events, ui.totalEvents());
            assertEquals(dataset.validRecords, ui.validRecords());
            assertEquals(dataset.malformed, ui.errors());
            for (var type : EventType.values())
                assertEquals(dataset.types.get(type), ui.categories().get(EventCategory.valueOf(type.name())));
            for (var outcome : EventOutcome.values())
                assertEquals(dataset.outcomes.get(outcome), ui.outcomes().get(com.auditlens.api.EventOutcome.valueOf(outcome.name())));
            // The existing row-based statistics must describe the same dataset.
            assertEquals(com.auditlens.api.SessionStatistics.from(session), ui);
        }
        assertEquals(com.auditlens.api.SessionStatistics.from(null), queries.statistics(null));
    }

    // AT-06 ----------------------------------------------------------------------------

    @Test void mixedReferenceSearchScenarios() throws Exception {
        var events = load(ReferenceDataset.MIXED).domainEvents();
        assertEquals(List.of(202L), serials(events, "CAROL", null, null));
        assertEquals(List.of(201L), serials(events, "  /etc/SHADOW ", null, null));
        assertEquals(List.of(205L), serials(events, "/tmp", null, null));
        assertEquals(List.of(201L, 205L), serials(events, "uid:1001", null, null));
        assertEquals(List.of(202L, 203L), serials(events, "sshd", EventType.AUTHENTICATION, null));
        assertEquals(List.of(202L), serials(events, "sshd", EventType.AUTHENTICATION, EventOutcome.SUCCESS));
        assertEquals(List.of(203L, 208L), serials(events, "", EventType.AUTHENTICATION, EventOutcome.UNKNOWN));
        assertEquals(List.of(203L, 206L, 207L, 208L), serials(events, "", null, EventOutcome.UNKNOWN));
        assertEquals(List.of(201L, 206L, 207L), serials(events, "", EventType.OTHER, null));
        assertEquals(List.of(204L), serials(events, "nginx", EventType.SYSTEM, EventOutcome.FAILURE));
        assertEquals(List.of(207L), serials(events, "quantum_audit", null, null));
        assertEquals(8, search.search(events, new EventFilter("lab", null, null)).size(), "node lab");
        assertEquals(List.of(), serials(events, "no-such-event", null, null));
        assertEquals(List.of(), serials(events, "carol", EventType.EXECUTION, null));
        assertEquals(events, search.search(events, new EventFilter("   ", null, null)));
    }

    @Test void identicalTimestampAndSerialOnTwoNodesStayDistinctAndOrdered() throws Exception {
        var events = load(ReferenceDataset.MIXED).domainEvents();
        var first = events.get(0); var second = events.get(1);
        assertEquals(201L, first.getKey().serial()); assertEquals(201L, second.getKey().serial());
        assertEquals("lab", first.getKey().node()); assertEquals("other", second.getKey().node());
        assertEquals(EventType.EXECUTION, first.getEventType());
        assertEquals(EventType.OTHER, second.getEventType());
        assertEquals(List.of(second), search.search(events, new EventFilter("other", null, EventOutcome.SUCCESS)));
    }

    @Test void demoAcceptanceScenariosFromDocsAcceptanceMd() throws Exception {
        var events = load(ReferenceDataset.DEMO).domainEvents();
        assertEquals(List.of(429L), serials(events, "shadow", EventType.EXECUTION, EventOutcome.FAILURE));
        assertEquals(4, search.search(events, new EventFilter("", null, EventOutcome.UNKNOWN)).size());
        assertEquals(32, search.search(events, EventFilter.all()).size());
        assertTrue(search.search(events, new EventFilter("no-such-event", null, null)).isEmpty());
    }

    @Test void uiSearchReturnsTheSessionRowsOfTheDomainMatches() throws Exception {
        var session = load(ReferenceDataset.DEMO);
        var uiFilter = new com.auditlens.api.EventFilter("  SHADOW ", null, null);
        var rows = queries.search(session, uiFilter);
        var domain = search.search(session.domainEvents(), SessionQueries.toDomainFilter(uiFilter));
        assertEquals(domain.size(), rows.size());
        for (int i = 0; i < rows.size(); i++) {
            int position = session.domainEvents().indexOf(domain.get(i));
            assertSame(session.events().get(position), rows.get(i));
        }
        assertSame(session.events(), queries.search(session, new com.auditlens.api.EventFilter("", null, null)));
        assertEquals(List.of(), queries.search(null, uiFilter));
        // UNKNOWN in the UI filter stays a real constraint; null stays All.
        var unknown = queries.search(session, new com.auditlens.api.EventFilter("", null, com.auditlens.api.EventOutcome.UNKNOWN));
        assertEquals(4, unknown.size());
        assertTrue(unknown.stream().allMatch(r -> r.outcome() == com.auditlens.api.EventOutcome.UNKNOWN));
    }

    @Test void filteringNeverChangesTheLoadedDataset() throws Exception {
        var session = load(ReferenceDataset.DEMO);
        var before = List.copyOf(session.domainEvents());
        search.search(session.domainEvents(), new EventFilter("root", EventType.AUTHENTICATION, EventOutcome.FAILURE));
        assertEquals(before, session.domainEvents());
        assertEquals(32, statistics.calculate(session.domainEvents()).getTotalEvents());
    }

    // AT-10 / replacement --------------------------------------------------------------

    @Test void statisticsMatchFixturesBeforeAndAfterClearingAndReplacingTheDataset() throws Exception {
        var repository = new InMemoryEventRepository();
        repository.addAll(load(ReferenceDataset.DEMO).domainEvents());
        assertCounts(ReferenceDataset.DEMO, repository.findAll());

        repository.clear();
        var cleared = statistics.calculate(repository.findAll());
        assertEquals(0, cleared.getTotalEvents());
        assertTrue(search.search(repository.findAll(), EventFilter.all()).isEmpty());

        // Replace: commit a complete new import only (no remnants of the previous one).
        var mixed = load(ReferenceDataset.MIXED);
        repository.clear(); repository.addAll(mixed.domainEvents());
        assertCounts(ReferenceDataset.MIXED, repository.findAll());
        assertTrue(search.search(repository.findAll(), new EventFilter("log-src-linux", null, null)).isEmpty());

        repository.clear(); repository.addAll(load(ReferenceDataset.SMALL).domainEvents());
        assertCounts(ReferenceDataset.SMALL, repository.findAll());
    }

    @Test void emptyAndDiagnosticOnlyImportsHaveZeroEventStatistics() throws Exception {
        for (var dataset : List.of(ReferenceDataset.EMPTY, ReferenceDataset.MALFORMED_ONLY)) {
            var session = load(dataset);
            assertTrue(session.domainEvents().isEmpty());
            assertEquals(0, statistics.calculate(session.domainEvents()).getTotalEvents());
            assertEquals(dataset.malformed, queries.statistics(session).errors());
        }
    }

    // helpers --------------------------------------------------------------------------

    private void assertCounts(ReferenceDataset dataset, List<AuditEvent> events) {
        var stats = statistics.calculate(events);
        assertEquals(dataset.events, stats.getTotalEvents(), dataset + " events");
        assertEquals(dataset.types, stats.getTypeCounts(), dataset + " categories");
        assertEquals(dataset.outcomes, stats.getOutcomeCounts(), dataset + " outcomes");
    }

    private List<Long> serials(List<AuditEvent> events, String text, EventType type, EventOutcome outcome) {
        return search.search(events, new EventFilter(text, type, outcome)).stream()
            .map(e -> e.getKey().serial()).toList();
    }

    private static int sum(java.util.Collection<Integer> values) {
        return values.stream().mapToInt(Integer::intValue).sum();
    }
}
