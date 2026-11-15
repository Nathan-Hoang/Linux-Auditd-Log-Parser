package com.auditlens.support;

import com.auditlens.model.EventOutcome;
import com.auditlens.model.EventType;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

/**
 * Reference logs with exact, independently derived expected counts (Member 5).
 * The numbers were worked out by hand from each fixture and the agreed rules in
 * plan section 5 (grouping key, classification precedence, explicit outcomes);
 * they are not copied from program output. See docs/SEARCH_STATISTICS.md for the
 * line-by-line derivation of the two new fixtures.
 *
 * <p>Column order: lines, valid records, malformed, blank, events,
 * EXECUTION, AUTHENTICATION, FILE_SYSTEM, SYSTEM, OTHER, SUCCESS, FAILURE, UNKNOWN.
 */
public enum ReferenceDataset {
    /** Milestone M3 fixture: 10 interleaved records forming 3 events. */
    SMALL("src/test/resources/reference/reference-small.log",
        10, 10, 0, 0, 3, 1, 1, 1, 0, 0, 2, 1, 0),
    /** Every category and outcome, conflict, unknown types, two nodes, malformed and blank lines. */
    MIXED("src/test/resources/reference/reference-mixed.log",
        17, 13, 2, 2, 9, 1, 3, 1, 1, 3, 3, 2, 4),
    /** Member 4's bundled demo (README "Bundled fixtures" table). */
    DEMO("samples/demo-audit.log",
        85, 81, 3, 1, 32, 12, 8, 6, 3, 3, 23, 5, 4),
    /** 256 shifted copies of DEMO (README "Large synthetic import fixture" table). */
    LARGE("samples/demo-audit-large.log",
        21_760, 20_736, 768, 256, 8_192, 3_072, 2_048, 1_536, 768, 768, 5_888, 1_280, 1_024),
    /** Empty file: an empty dataset, not an error. */
    EMPTY("samples/empty.log", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    /** Diagnostics only: zero valid records. */
    MALFORMED_ONLY("samples/malformed.log", 2, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    public final Path path;
    public final int lines, validRecords, malformed, blank, events;
    public final Map<EventType, Integer> types = new EnumMap<>(EventType.class);
    public final Map<EventOutcome, Integer> outcomes = new EnumMap<>(EventOutcome.class);

    ReferenceDataset(String path, int lines, int validRecords, int malformed, int blank, int events,
                     int execution, int authentication, int fileSystem, int system, int other,
                     int success, int failure, int unknown) {
        this.path = Path.of(path);
        this.lines = lines; this.validRecords = validRecords; this.malformed = malformed;
        this.blank = blank; this.events = events;
        types.put(EventType.EXECUTION, execution); types.put(EventType.AUTHENTICATION, authentication);
        types.put(EventType.FILE_SYSTEM, fileSystem); types.put(EventType.SYSTEM, system);
        types.put(EventType.OTHER, other);
        outcomes.put(EventOutcome.SUCCESS, success); outcomes.put(EventOutcome.FAILURE, failure);
        outcomes.put(EventOutcome.UNKNOWN, unknown);
    }
}
