package com.auditlens.repository;

import com.auditlens.model.AuditEvent;

import java.util.Collection;
import java.util.List;

public interface EventRepository {
    void add(AuditEvent event);
    void addAll(Collection<AuditEvent> events);
    List<AuditEvent> findAll();
    void clear();
    int size();
}
