package com.auditlens.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ModelImmutabilityTest {
    @Test
    void recordAndEventDefensivelyCopyCollections() {
        EventKey key = new EventKey("host", Instant.EPOCH, 1);
        var fields = new HashMap<>(Map.of("exe", "/usr/bin/id"));
        var record = new AuditRecord("EXECVE", key, fields, "raw", 1);
        fields.put("exe", "/changed");
        assertEquals("/usr/bin/id", record.getField("exe"));
        assertThrows(UnsupportedOperationException.class, () -> record.getFields().put("x", "y"));

        var records = new ArrayList<>(List.of(record));
        var event = new GenericAuditEvent(key, records, EventOutcome.UNKNOWN);
        records.clear();
        assertEquals(List.of(record), event.getRecords());
        assertThrows(UnsupportedOperationException.class, () -> event.getRecords().clear());
    }

    @Test
    void eventRequiresNonEmptyRecordsWithMatchingKey() {
        EventKey key = new EventKey("host", Instant.EPOCH, 1);
        assertThrows(IllegalArgumentException.class,
            () -> new GenericAuditEvent(key, List.of(), EventOutcome.UNKNOWN));
        var mismatched = new AuditRecord("OTHER", new EventKey("host", Instant.EPOCH, 2),
            Map.of(), "raw", 1);
        assertThrows(IllegalArgumentException.class,
            () -> new GenericAuditEvent(key, List.of(mismatched), EventOutcome.UNKNOWN));
    }

    @Test
    void filterNormalizesNullAndWhitespaceSearchText() {
        assertEquals("", new EventFilter(null, null, null).getSearchText());
        assertEquals("login", new EventFilter("  login  ", null, null).getSearchText());
    }

    @Test
    void statisticsExposeAllEnumCountsAsAnImmutableSnapshot() {
        var stats = AuditStatistics.from(List.of());
        assertEquals(0, stats.getTotalEvents());
        assertEquals(EventType.values().length, stats.getTypeCounts().size());
        assertEquals(EventOutcome.values().length, stats.getOutcomeCounts().size());
        assertThrows(UnsupportedOperationException.class,
            () -> stats.getTypeCounts().put(EventType.OTHER, 1));
    }
}
