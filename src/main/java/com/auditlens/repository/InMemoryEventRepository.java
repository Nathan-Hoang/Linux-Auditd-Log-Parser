package com.auditlens.repository;

import com.auditlens.model.AuditEvent;
import java.util.*;

/** Preserves insertion order and duplicates. Not intended for concurrent mutation. */
public final class InMemoryEventRepository implements EventRepository {
    private final List<AuditEvent> events = new ArrayList<>();
    @Override public void add(AuditEvent event) { events.add(Objects.requireNonNull(event, "event")); }
    @Override public void addAll(Collection<AuditEvent> events) {
        // Validate/copy the complete batch before mutating active storage.
        var batch = List.copyOf(events);
        this.events.addAll(batch);
    }
    @Override public List<AuditEvent> findAll() { return List.copyOf(events); }
    @Override public void clear() { events.clear(); }
    @Override public int size() { return events.size(); }
}
