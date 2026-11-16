package com.auditlens.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class EventKeyTest {
    @Test
    void equalityAndHashCodeUseAllIdentityFields() {
        Instant timestamp = Instant.parse("2026-01-01T00:00:00Z");
        var first = new EventKey("host-a", timestamp, 9);
        var same = new EventKey("host-a", timestamp, 9);

        assertEquals(first, same);
        assertEquals(first.hashCode(), same.hashCode());
        assertNotEquals(first, new EventKey("host-b", timestamp, 9));
        assertNotEquals(first, new EventKey("host-a", timestamp.plusNanos(1), 9));
        assertNotEquals(first, new EventKey("host-a", timestamp, 10));
    }

    @Test
    void compareToOrdersByTimestampThenSerialThenNode() {
        Instant timestamp = Instant.parse("2026-01-01T00:00:00Z");
        var earliest = new EventKey("z", timestamp, 1);
        var nextSerial = new EventKey("z", timestamp, 2);
        var nextNode = new EventKey("a", timestamp, 2);
        var nextTime = new EventKey("a", timestamp.plusNanos(1), 1);

        assertTrue(earliest.compareTo(nextSerial) < 0);
        assertTrue(nextSerial.compareTo(nextNode) > 0);
        assertTrue(nextSerial.compareTo(nextTime) < 0);
        assertEquals(0, nextSerial.compareTo(new EventKey("z", timestamp, 2)));
    }

    @Test
    void nullNodeNormalizesToEmptyAndTimestampIsRequired() {
        assertEquals("", new EventKey(null, Instant.EPOCH, 1).node());
        assertThrows(NullPointerException.class, () -> new EventKey("host", null, 1));
    }
}
