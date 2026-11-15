package com.auditlens.service;

import com.auditlens.model.AuditStatistics;
import com.auditlens.model.EventFilter;
import com.auditlens.model.EventOutcome;
import com.auditlens.model.EventType;
import com.auditlens.repository.InMemoryEventRepository;
import com.auditlens.support.MockEvents;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StatisticsServiceTest {
    private final StatisticsService service = new StatisticsService();

    @Test void countsEveryCategoryAndOutcomeIncludingUnknown() {
        var stats = service.calculate(MockEvents.all());
        assertEquals(6, stats.getTotalEvents());
        assertEquals(1, stats.getTypeCount(EventType.EXECUTION));
        assertEquals(2, stats.getTypeCount(EventType.AUTHENTICATION));
        assertEquals(1, stats.getTypeCount(EventType.FILE_SYSTEM));
        assertEquals(1, stats.getTypeCount(EventType.SYSTEM));
        assertEquals(1, stats.getTypeCount(EventType.OTHER));
        assertEquals(2, stats.getOutcomeCount(EventOutcome.SUCCESS));
        assertEquals(2, stats.getOutcomeCount(EventOutcome.FAILURE));
        assertEquals(2, stats.getOutcomeCount(EventOutcome.UNKNOWN));
    }

    @Test void categoryAndOutcomeTotalsEachEqualTotalEvents() {
        var stats = service.calculate(MockEvents.all());
        assertEquals(stats.getTotalEvents(), stats.getTypeCounts().values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(stats.getTotalEvents(), stats.getOutcomeCounts().values().stream().mapToInt(Integer::intValue).sum());
    }

    @Test void zeroCountsArePresentForMissingCategoriesAndOutcomes() {
        var stats = service.calculate(List.of(MockEvents.aliceLogin()));
        assertEquals(EventType.values().length, stats.getTypeCounts().size());
        assertEquals(0, stats.getTypeCount(EventType.SYSTEM));
        assertEquals(0, stats.getOutcomeCount(EventOutcome.UNKNOWN));
        assertEquals(AuditStatistics.empty(), service.calculate(List.of()));
    }

    @Test void datasetStatisticsIgnoreTheCurrentFilter() {
        var events = MockEvents.all();
        var shown = new SearchService().search(events, new EventFilter("", EventType.AUTHENTICATION, null));
        assertEquals(2, shown.size());
        assertEquals(6, service.calculate(events).getTotalEvents(), "counters describe the complete dataset");
    }

    @Test void statisticsFollowRepositoryClearAndReplacement() {
        var repository = new InMemoryEventRepository();
        repository.addAll(MockEvents.all());
        assertEquals(6, service.calculate(repository.findAll()).getTotalEvents());

        repository.clear();
        assertEquals(AuditStatistics.empty(), service.calculate(repository.findAll()));

        repository.addAll(List.of(MockEvents.nginxStartFailed(), MockEvents.unfamiliarRecord()));
        var replaced = service.calculate(repository.findAll());
        assertEquals(2, replaced.getTotalEvents());
        assertEquals(1, replaced.getTypeCount(EventType.SYSTEM));
        assertEquals(0, replaced.getTypeCount(EventType.EXECUTION), "nothing from the previous dataset remains");
    }

    @Test void rejectsNullCollectionsAndEvents() {
        assertThrows(NullPointerException.class, () -> service.calculate(null));
        assertThrows(NullPointerException.class, () -> service.calculate(Arrays.asList(MockEvents.aliceLogin(), null)));
    }
}
