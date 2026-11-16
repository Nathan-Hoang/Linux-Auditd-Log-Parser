package com.auditlens.service;

import com.auditlens.model.AuditEvent;
import com.auditlens.model.AuditRecord;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

public final class EventAssembler {
    private final EventClassifier classifier;

    public EventAssembler() {
        this(new EventClassifier());
    }

    public EventAssembler(EventClassifier classifier) {
        this.classifier = Objects.requireNonNull(classifier, "classifier");
    }

    public List<AuditEvent> assemble(List<AuditRecord> records) {
        Objects.requireNonNull(records, "records");
        var groups = new LinkedHashMap<com.auditlens.model.EventKey, List<AuditRecord>>();
        for (AuditRecord record : records) {
            Objects.requireNonNull(record, "records cannot contain null");
            groups.computeIfAbsent(record.getKey(), ignored -> new ArrayList<>()).add(record);
        }
        return groups.values().stream().map(classifier::classify)
            .sorted(Comparator.comparing(AuditEvent::getKey)).toList();
    }
}
