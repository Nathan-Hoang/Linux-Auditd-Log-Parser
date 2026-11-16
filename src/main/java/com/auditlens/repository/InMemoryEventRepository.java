package com.auditlens.repository;

import com.auditlens.model.AuditEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

public final class InMemoryEventRepository implements EventRepository {
    private final List<AuditEvent> events = new ArrayList<>();

    @Override public void add(AuditEvent event) {
        events.add(Objects.requireNonNull(event, "event"));
    }

    @Override public void addAll(Collection<AuditEvent> events) {
        Objects.requireNonNull(events, "events");
        List<AuditEvent> additions = List.copyOf(events);
        this.events.addAll(additions);
    }

    @Override public List<AuditEvent> findAll() {
        return List.copyOf(events);
    }

    @Override public void clear() { events.clear(); }
    @Override public int size() { return events.size(); }
}
