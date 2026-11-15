package com.auditlens.service;

import com.auditlens.model.*;
import java.util.*;
import java.util.concurrent.CancellationException;

/** Groups in input order and returns events ordered by timestamp, serial, then node. */
public final class EventAssembler {
    private final EventClassifier classifier;

    public EventAssembler(EventClassifier classifier) {
        this.classifier = Objects.requireNonNull(classifier, "classifier");
    }

    public List<AuditEvent> assemble(List<AuditRecord> records) {
        Objects.requireNonNull(records, "records");
        var groups = new LinkedHashMap<EventKey, List<AuditRecord>>();
        for (var record : records) {
            checkInterrupted();
            Objects.requireNonNull(record, "record");
            groups.computeIfAbsent(record.key(), ignored -> new ArrayList<>()).add(record);
        }
        var events = new ArrayList<AuditEvent>();
        for (var group : groups.values()) {
            checkInterrupted();
            events.add(classifier.classify(group));
        }
        events.sort(Comparator.comparing((AuditEvent e) -> e.getKey().timestamp())
            .thenComparingLong(e -> e.getKey().serial()).thenComparing(e -> e.getKey().node()));
        return List.copyOf(events);
    }

    static void checkInterrupted() {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException("Assembly interrupted");
    }
}
