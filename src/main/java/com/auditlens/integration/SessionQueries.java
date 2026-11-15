package com.auditlens.integration;

import com.auditlens.api.EventCategory;
import com.auditlens.api.EventRow;
import com.auditlens.api.ImportSession;
import com.auditlens.api.SessionStatistics;
import com.auditlens.model.AuditEvent;
import com.auditlens.model.AuditStatistics;
import com.auditlens.model.EventFilter;
import com.auditlens.model.EventOutcome;
import com.auditlens.model.EventType;
import com.auditlens.service.SearchService;
import com.auditlens.service.StatisticsService;

import java.util.EnumMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Bridges the presentation boundary ({@code com.auditlens.api}) to the domain
 * {@link SearchService} and {@link StatisticsService}.
 *
 * <p>Matching and counting always run on {@link ImportSession#domainEvents()};
 * the presentation rows are only looked up afterwards. {@code ImportSession}
 * derives {@code events().get(i)} from {@code domainEvents().get(i)}, so the
 * mapping is by position. Returned rows are the session's own references, in
 * dataset order. JavaFX-free; quick enough for the UI thread at MVP sizes.
 */
public final class SessionQueries {
    private final SearchService searchService;
    private final StatisticsService statisticsService;

    public SessionQueries(SearchService searchService, StatisticsService statisticsService) {
        this.searchService = Objects.requireNonNull(searchService, "searchService");
        this.statisticsService = Objects.requireNonNull(statisticsService, "statisticsService");
    }

    public SessionQueries() { this(new SearchService(), new StatisticsService()); }

    /** Converts the UI filter. null category/outcome stay "All"; UNKNOWN stays a real constraint. */
    public static EventFilter toDomainFilter(com.auditlens.api.EventFilter filter) {
        Objects.requireNonNull(filter, "filter");
        return new EventFilter(filter.text(),
            filter.category() == null ? null : EventType.valueOf(filter.category().name()),
            filter.outcome() == null ? null : EventOutcome.valueOf(filter.outcome().name()));
    }

    /** Domain matches for a session; null session means the empty workspace. */
    public List<AuditEvent> searchDomain(ImportSession session, EventFilter filter) {
        Objects.requireNonNull(filter, "filter");
        if (session == null) return List.of();
        return searchService.search(session.domainEvents(), filter);
    }

    /** Presentation rows of the matching events, in dataset order. */
    public List<EventRow> search(ImportSession session, com.auditlens.api.EventFilter filter) {
        Objects.requireNonNull(filter, "filter");
        if (session == null) return List.of();
        var matches = searchDomain(session, toDomainFilter(filter));
        if (matches.size() == session.domainEvents().size()) return session.events();
        var domain = session.domainEvents();
        var rows = session.events();
        var result = new ArrayList<EventRow>(matches.size());
        int next = 0;
        // Preserve each occurrence even when the same object appears more than once.
        for (int i = 0; i < domain.size() && next < matches.size(); i++) {
            if (domain.get(i) == matches.get(next)) {
                result.add(rows.get(i));
                next++;
            }
        }
        return List.copyOf(result);
    }

    /** Event statistics for the complete dataset of a session (empty for null). */
    public AuditStatistics statisticsDomain(ImportSession session) {
        return session == null ? AuditStatistics.empty() : statisticsService.calculate(session.domainEvents());
    }

    /**
     * Statistics in the UI's format. Event counts come from {@link StatisticsService};
     * valid-record and malformed-line counts come from the import metadata.
     */
    public SessionStatistics statistics(ImportSession session) {
        AuditStatistics stats = statisticsDomain(session);
        var categories = new EnumMap<EventCategory, Integer>(EventCategory.class);
        stats.getTypeCounts().forEach((type, count) -> categories.put(EventCategory.valueOf(type.name()), count));
        var outcomes = new EnumMap<com.auditlens.api.EventOutcome, Integer>(com.auditlens.api.EventOutcome.class);
        stats.getOutcomeCounts().forEach((outcome, count) ->
            outcomes.put(com.auditlens.api.EventOutcome.valueOf(outcome.name()), count));
        int records = session == null ? 0 : session.validRecords();
        int errors = session == null ? 0 : session.issues().size();
        return new SessionStatistics(stats.getTotalEvents(), records, errors, categories, outcomes);
    }
}
