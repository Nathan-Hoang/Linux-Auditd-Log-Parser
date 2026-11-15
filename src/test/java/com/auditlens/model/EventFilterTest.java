package com.auditlens.model;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class EventFilterTest {

    @Test void nullAndBlankTextMeanNoKeywordAndTextIsTrimmed() {
        assertEquals("", new EventFilter(null, null, null).getSearchText());
        assertFalse(new EventFilter("   \t ", null, null).hasKeyword());
        assertEquals("sshd", new EventFilter("  sshd \n", null, null).getSearchText());
    }

    @Test void absentSelectionMeansAllAndUnknownIsARealConstraint() {
        var all = EventFilter.all();
        assertEquals(Optional.empty(), all.getEventType());
        assertEquals(Optional.empty(), all.getOutcome());
        assertTrue(all.isUnrestricted());
        var unknown = all.withOutcome(EventOutcome.UNKNOWN);
        assertEquals(Optional.of(EventOutcome.UNKNOWN), unknown.getOutcome());
        assertFalse(unknown.isUnrestricted());
        assertNotEquals(all, unknown);
    }

    @Test void withersReturnNewFiltersAndKeepOtherCriteria() {
        var base = new EventFilter("root", EventType.AUTHENTICATION, null);
        var failed = base.withOutcome(EventOutcome.FAILURE);
        assertEquals(new EventFilter("root", EventType.AUTHENTICATION, EventOutcome.FAILURE), failed);
        assertEquals(Optional.empty(), base.getOutcome(), "original filter is unchanged");
        assertEquals("ssh", failed.withSearchText(" ssh ").getSearchText());
        assertEquals(Optional.empty(), failed.withEventType(null).getEventType());
        assertEquals(EventFilter.all(), new EventFilter("", null, null));
        assertEquals(EventFilter.all().hashCode(), new EventFilter(null, null, null).hashCode());
    }
}
