package com.auditlens.service;

import com.auditlens.model.AuditEvent;
import com.auditlens.model.AuditStatistics;

import java.util.Collection;
import java.util.Objects;

public final class StatisticsService {
    public AuditStatistics calculate(Collection<AuditEvent> events) {
        return AuditStatistics.from(Objects.requireNonNull(events, "events"));
    }
}
