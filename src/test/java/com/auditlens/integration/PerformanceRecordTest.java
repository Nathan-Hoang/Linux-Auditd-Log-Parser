package com.auditlens.integration;

import com.auditlens.model.EventFilter;
import com.auditlens.model.EventOutcome;
import com.auditlens.model.EventType;
import com.auditlens.service.SearchService;
import com.auditlens.service.StatisticsService;
import com.auditlens.support.ReferenceDataset;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AT-11 evidence: measures import, search and statistics on the large reference log
 * and writes {@code target/member5-performance.txt} (JDK, OS, CPU count, max heap,
 * timings, heap used). Thresholds are deliberately generous so the test records
 * numbers rather than failing on slower laptops; copy the file into the report.
 */
class PerformanceRecordTest {

    @Test void recordsImportSearchAndStatisticsTimingsForTheLargeFixture() throws Exception {
        var dataset = ReferenceDataset.LARGE;
        var runtime = Runtime.getRuntime();
        System.gc();
        long heapBefore = runtime.totalMemory() - runtime.freeMemory();

        long t0 = System.nanoTime();
        var session = SearchStatisticsIntegrationTest.load(dataset);
        long importNanos = System.nanoTime() - t0;
        long heapAfterImport = runtime.totalMemory() - runtime.freeMemory();
        var events = session.domainEvents();
        assertEquals(dataset.events, events.size());

        var search = new SearchService();
        var statistics = new StatisticsService();
        var filters = List.of(
            EventFilter.all(),
            new EventFilter("shadow", null, null),
            new EventFilter("root", EventType.AUTHENTICATION, EventOutcome.FAILURE),
            new EventFilter("no-such-event", null, null),
            new EventFilter("", null, EventOutcome.UNKNOWN));
        for (int warm = 0; warm < 3; warm++) for (var f : filters) search.search(events, f);

        var lines = new ArrayList<String>();
        long worstSearch = 0;
        for (var filter : filters) {
            long best = Long.MAX_VALUE; int matches = 0;
            for (int run = 0; run < 5; run++) {
                long s = System.nanoTime();
                matches = search.search(events, filter).size();
                best = Math.min(best, System.nanoTime() - s);
            }
            worstSearch = Math.max(worstSearch, best);
            lines.add(String.format(Locale.ROOT, "search %-75s %6d matches  %8.2f ms", filter, matches, best / 1e6));
        }
        long s = System.nanoTime();
        var stats = statistics.calculate(events);
        long statsNanos = System.nanoTime() - s;
        assertEquals(dataset.events, stats.getTotalEvents());

        var report = new ArrayList<String>();
        report.add("Member 5 performance record (AT-11) — " + Instant.now());
        report.add("JDK " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + "), "
            + System.getProperty("os.name") + " " + System.getProperty("os.arch")
            + ", CPUs " + runtime.availableProcessors() + ", max heap " + runtime.maxMemory() / (1024 * 1024) + " MiB");
        report.add("Fixture " + dataset.path + ": " + Files.size(dataset.path) + " bytes, " + session.totalLines()
            + " lines, " + session.validRecords() + " records, " + events.size() + " events, "
            + session.issues().size() + " malformed, " + session.ignoredBlankLines() + " blank");
        report.add(String.format(Locale.ROOT, "import (reader + assembler/classifier): %.1f ms", importNanos / 1e6));
        report.add(String.format(Locale.ROOT, "heap used after import: ~%d MiB (before: ~%d MiB)",
            heapAfterImport / (1024 * 1024), heapBefore / (1024 * 1024)));
        report.addAll(lines);
        report.add(String.format(Locale.ROOT, "statistics over all events: %.2f ms", statsNanos / 1e6));
        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target/member5-performance.txt"), report);
        report.forEach(System.out::println);

        assertTrue(worstSearch < 2_000_000_000L, "a single search should stay well under 2 s");
    }
}
