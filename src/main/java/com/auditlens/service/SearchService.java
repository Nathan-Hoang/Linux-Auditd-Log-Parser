package com.auditlens.service;

import com.auditlens.model.AuditEvent;
import com.auditlens.model.AuditRecord;
import com.auditlens.model.EventFilter;
import com.auditlens.model.EventOutcome;
import com.auditlens.model.EventType;
import com.auditlens.model.FileSystemEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Stateless event search (UC-04) and filtering (UC-05).
 *
 * <p>An event matches when <em>all</em> selected conditions hold (AND):
 * category (if selected), outcome (if selected) and keyword (if not blank).
 * The keyword is matched case-insensitively ({@link Locale#ROOT}) as a substring of the
 * event's searchable text: node and serial, user/UID, executable, summary,
 * every detail value (command, paths, UIDs, terminal, address, service, ...),
 * file paths and every raw record line.
 *
 * <p>The result keeps the input iteration order and returns the same event
 * references. The input collection is never modified. JavaFX-free.
 */
public final class SearchService {
    /** Separator that a trimmed keyword cannot contain, so matches never span two fields. */
    private static final char SEPARATOR = '\u0000';

    /**
     * @return unmodifiable list of matching events in input order
     * @throws NullPointerException if events, filter or any event is null
     */
    public List<AuditEvent> search(Collection<AuditEvent> events, EventFilter filter) {
        Objects.requireNonNull(events, "events");
        Objects.requireNonNull(filter, "filter");
        EventType type = filter.getEventType().orElse(null);
        EventOutcome outcome = filter.getOutcome().orElse(null);
        String needle = normalize(filter.getSearchText());
        var result = new ArrayList<AuditEvent>();
        for (AuditEvent event : events) {
            Objects.requireNonNull(event, "event");
            if (matches(event, type, outcome, needle)) result.add(event);
        }
        return Collections.unmodifiableList(result);
    }

    /** Single-event form of {@link #search}; useful for UI predicates and tests. */
    public boolean matches(AuditEvent event, EventFilter filter) {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(filter, "filter");
        return matches(event, filter.getEventType().orElse(null), filter.getOutcome().orElse(null),
            normalize(filter.getSearchText()));
    }

    private boolean matches(AuditEvent event, EventType type, EventOutcome outcome, String needle) {
        if (type != null && event.getEventType() != type) return false;
        if (outcome != null && event.getOutcome() != outcome) return false;
        return needle.isEmpty() || normalize(searchableText(event)).contains(needle);
    }

    /** The text a keyword is matched against. Package-private for tests and documentation. */
    static String searchableText(AuditEvent event) {
        var text = new StringBuilder(256);
        append(text, event.getKey().node());
        append(text, Long.toString(event.getKey().serial()));
        append(text, event.getUser());
        append(text, event.getExecutable());
        append(text, event.getSummary());
        for (String value : event.getDetails().values()) append(text, value);
        if (event instanceof FileSystemEvent file) for (String path : file.getPaths()) append(text, path);
        for (AuditRecord record : event.getRecords()) append(text, record.rawLine());
        return text.toString();
    }

    private static void append(StringBuilder text, String value) {
        if (value != null && !value.isEmpty()) text.append(value).append(SEPARATOR);
    }

    private static String normalize(String value) { return value.strip().toLowerCase(Locale.ROOT); }
}
