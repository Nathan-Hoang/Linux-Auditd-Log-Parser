package com.auditlens.api;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * Teammate integration seam. Implement this using LogParser, EventAssembler,
 * SearchService and StatisticsService; keep JavaFX out of that implementation.
 * load/demo run on a worker. search/statistics run on the UI thread and must be quick.
 */
public interface AnalysisGateway {
    record Progress(double fraction, String message) { }
    ImportSession load(Path path, Consumer<Progress> progress) throws Exception;
    ImportSession demo(Consumer<Progress> progress) throws Exception;
    List<EventRow> search(List<EventRow> events, EventFilter filter);
    SessionStatistics statistics(ImportSession session);
    String modeLabel();
}
