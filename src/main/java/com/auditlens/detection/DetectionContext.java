package com.auditlens.detection;

import com.auditlens.model.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import static com.auditlens.detection.Rules.*;

/** A chronological snapshot preserving original dataset positions and repeated occurrences. */
public final class DetectionContext {
    public record Entry(int index, AuditEvent event) {
        public Finding.EventReference reference() { return new Finding.EventReference(index, event.getKey()); }
    }
    private final List<Entry> chronological;
    public DetectionContext(List<AuditEvent> events) {
        var entries = new ArrayList<Entry>();
        for (int i = 0; i < events.size(); i++) { checkCancelled(); entries.add(new Entry(i, Objects.requireNonNull(events.get(i)))); }
        entries.sort(Comparator.comparing((Entry e) -> e.event().getKey()).thenComparingInt(Entry::index));
        chronological = List.copyOf(entries);
    }
    public List<Entry> events() { return chronological; }
    public static void checkCancelled() {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException("Detection cancelled");
    }
    public static List<String> values(AuditEvent e, Field field) {
        String single = switch (field) {
            case CATEGORY -> e.getEventType().name().toLowerCase(Locale.ROOT);
            case OUTCOME -> e.getOutcome().name().toLowerCase(Locale.ROOT);
            case HOST -> e.getKey().node();
            case ACCOUNT -> e.getDetails().getOrDefault("Account", "");
            case UID -> e.getDetails().getOrDefault("UID", "");
            case EXECUTABLE -> e.getExecutable();
            case COMMAND -> e.getDetails().getOrDefault("Command", "");
            case PID -> e.getDetails().getOrDefault("PID", "");
            case PPID -> e.getDetails().getOrDefault("Parent PID", "");
            case PATH -> "";
        };
        if (field != Field.PATH) return single.isBlank() ? List.of() : List.of(single);
        if (e instanceof FileSystemEvent f) return f.getPaths();
        return e.getRecords().stream().filter(r -> r.recordType().equals("PATH"))
            .map(r -> r.getField("name")).filter(Objects::nonNull).filter(s -> !s.isBlank()).toList();
    }
}
