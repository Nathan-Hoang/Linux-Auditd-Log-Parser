package com.auditlens.model;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AuditStatisticsTest {

    private static Map<EventType, Integer> types(int ex, int au, int fs, int sy, int ot) {
        var map = new EnumMap<EventType, Integer>(EventType.class);
        map.put(EventType.EXECUTION, ex); map.put(EventType.AUTHENTICATION, au);
        map.put(EventType.FILE_SYSTEM, fs); map.put(EventType.SYSTEM, sy); map.put(EventType.OTHER, ot);
        return map;
    }
    private static Map<EventOutcome, Integer> outcomes(int s, int f, int u) {
        var map = new EnumMap<EventOutcome, Integer>(EventOutcome.class);
        map.put(EventOutcome.SUCCESS, s); map.put(EventOutcome.FAILURE, f); map.put(EventOutcome.UNKNOWN, u);
        return map;
    }

    @Test void emptyHasEveryCategoryAndOutcomeWithZero() {
        var empty = AuditStatistics.empty();
        assertEquals(0, empty.getTotalEvents());
        assertEquals(EventType.values().length, empty.getTypeCounts().size());
        assertEquals(EventOutcome.values().length, empty.getOutcomeCounts().size());
        for (var type : EventType.values()) assertEquals(0, empty.getTypeCount(type));
        for (var outcome : EventOutcome.values()) assertEquals(0, empty.getOutcomeCount(outcome));
    }

    @Test void rejectsTotalsThatDoNotReconcile() {
        assertThrows(IllegalArgumentException.class,
            () -> new AuditStatistics(3, types(1, 1, 0, 0, 0), outcomes(1, 1, 1)));
        assertThrows(IllegalArgumentException.class,
            () -> new AuditStatistics(3, types(1, 1, 1, 0, 0), outcomes(1, 1, 0)));
        assertThrows(IllegalArgumentException.class,
            () -> new AuditStatistics(-1, types(0, 0, 0, 0, 0), outcomes(0, 0, 0)));
    }

    @Test void rejectsMissingOrNegativeEntries() {
        var missing = types(1, 0, 0, 0, 0); missing.remove(EventType.OTHER);
        assertThrows(IllegalArgumentException.class, () -> new AuditStatistics(1, missing, outcomes(1, 0, 0)));
        assertThrows(IllegalArgumentException.class,
            () -> new AuditStatistics(0, types(1, -1, 0, 0, 0), outcomes(0, 0, 0)));
        assertThrows(NullPointerException.class, () -> new AuditStatistics(0, null, outcomes(0, 0, 0)));
    }

    @Test void isImmutableAndDefensivelyCopied() {
        var typeInput = types(2, 0, 0, 0, 1);
        var stats = new AuditStatistics(3, typeInput, outcomes(1, 1, 1));
        typeInput.put(EventType.EXECUTION, 99);
        assertEquals(2, stats.getTypeCount(EventType.EXECUTION));
        assertThrows(UnsupportedOperationException.class, () -> stats.getTypeCounts().put(EventType.OTHER, 5));
        assertThrows(UnsupportedOperationException.class, () -> stats.getOutcomeCounts().clear());
        assertEquals(new AuditStatistics(3, types(2, 0, 0, 0, 1), outcomes(1, 1, 1)), stats);
    }
}
