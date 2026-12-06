package com.auditlens.detection;

import com.auditlens.model.EventKey;
import java.time.Instant;
import java.util.*;

/** Analysis of evidence, separate from the recorded activity itself. References are session-local. */
public record Finding(String ruleId, String ruleName, Rules.Severity severity, String explanation,
                      Instant firstObserved, Instant lastObserved, int matchedEventCount,
                      List<EventReference> evidence) {
    public record EventReference(int sessionIndex, EventKey key) {
        public EventReference { if (sessionIndex < 0) throw new IllegalArgumentException(); Objects.requireNonNull(key); }
    }
    public Finding {
        Objects.requireNonNull(ruleId); Objects.requireNonNull(ruleName); Objects.requireNonNull(severity);
        Objects.requireNonNull(explanation); Objects.requireNonNull(firstObserved); Objects.requireNonNull(lastObserved);
        evidence = List.copyOf(evidence);
        if (evidence.isEmpty() || matchedEventCount < evidence.size() || firstObserved.isAfter(lastObserved))
            throw new IllegalArgumentException("Invalid finding evidence");
    }
    public boolean evidenceTruncated() { return evidence.size() < matchedEventCount; }
}
