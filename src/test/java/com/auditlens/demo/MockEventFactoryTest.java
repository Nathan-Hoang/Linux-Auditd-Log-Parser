package com.auditlens.demo;

import com.auditlens.model.EventOutcome;
import com.auditlens.model.EventType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MockEventFactoryTest {
    @Test
    void createsAllEventTypesAndOutcomes() {
        var events = MockEventFactory.createEvents();

        assertEquals(EventType.values().length, events.stream()
            .map(event -> event.getEventType()).distinct().count());
        assertEquals(EventOutcome.values().length, events.stream()
            .map(event -> event.getOutcome()).distinct().count());
        assertEquals(5, events.size());
    }
}
