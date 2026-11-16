package com.auditlens.service;

import com.auditlens.model.AuditEvent;
import com.auditlens.model.EventFilter;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class SearchService {
    public List<AuditEvent> search(Collection<AuditEvent> events, EventFilter filter) {
        Objects.requireNonNull(events, "events");
        Objects.requireNonNull(filter, "filter");
        String query = filter.getSearchText().toLowerCase(Locale.ROOT);
        return List.copyOf(events).stream()
            .filter(event -> filter.getEventType() == null
                || event.getEventType() == filter.getEventType())
            .filter(event -> filter.getOutcome() == null || event.getOutcome() == filter.getOutcome())
            .filter(event -> query.isEmpty() || searchableText(event).contains(query))
            .toList();
    }

    private static String searchableText(AuditEvent event) {
        var text = new StringBuilder(event.getSummary()).append(' ')
            .append(event.getEventType()).append(' ').append(event.getOutcome());
        append(text, event.getUser());
        append(text, event.getExecutable());
        for (var record : event.getRecords()) {
            append(text, record.getRecordType());
            append(text, record.getRawLine());
            record.getFields().forEach((key, value) -> {
                append(text, key);
                append(text, value);
            });
        }
        return text.toString().toLowerCase(Locale.ROOT);
    }

    private static void append(StringBuilder text, String value) {
        if (value != null) text.append(' ').append(value);
    }
}
