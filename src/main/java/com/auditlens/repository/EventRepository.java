package com.auditlens.repository;

import com.auditlens.model.AuditEvent;
import java.util.Collection;
import java.util.List;

/** Single-owner (UI-thread in the application) storage for the completed import. */
public interface EventRepository {
    void add(AuditEvent event);
    void addAll(Collection<AuditEvent> events);
    List<AuditEvent> findAll();
    void clear();
    int size();
}
