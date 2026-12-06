package com.auditlens.detection;

import com.auditlens.model.AuditEvent;
import java.time.Instant;
import java.util.*;
import java.util.function.Predicate;

/** Inclusive sliding window and per-rule/group cooldown, measured in log time. */
public final class ThresholdRule implements DetectionRule {
    private final Rules.Definition definition;
    private final Predicate<AuditEvent> predicate;
    ThresholdRule(Rules.Definition definition, Predicate<AuditEvent> predicate) { this.definition = definition; this.predicate = predicate; }
    @Override public String id() { return definition.id(); }
    @Override public void evaluate(DetectionContext context, FindingSink sink) {
        var a = definition.aggregation().orElseThrow();
        var windows = new HashMap<List<String>, ArrayDeque<DetectionContext.Entry>>();
        var lastAlert = new HashMap<List<String>, Instant>();
        for (var entry : context.events()) {
            DetectionContext.checkCancelled();
            if (!predicate.test(entry.event())) continue;
            var group = new ArrayList<String>();
            for (var field : a.groupBy()) {
                var values = DetectionContext.values(entry.event(), field);
                if (values.isEmpty()) break;
                group.add(values.getFirst());
            }
            if (group.size() != a.groupBy().size()) { sink.excluded(id()); continue; }
            var key = List.copyOf(group);
            var queue = windows.computeIfAbsent(key, ignored -> new ArrayDeque<>());
            var now = entry.event().getKey().timestamp();
            while (!queue.isEmpty() && java.time.Duration.between(queue.getFirst().event().getKey().timestamp(), now).compareTo(a.window()) > 0)
                queue.removeFirst();
            queue.addLast(entry);
            var previous = lastAlert.get(key);
            if (queue.size() >= a.threshold() && (previous == null || java.time.Duration.between(previous, now).compareTo(a.cooldown()) >= 0)) {
                StringJoiner labels = new StringJoiner(", ");
                for (int i = 0; i < key.size(); i++) labels.add(a.groupBy().get(i).name().toLowerCase(Locale.ROOT) + "=" + key.get(i));
                sink.emit(new Finding(id(), definition.name(), definition.severity(), definition.description() + " "
                    + queue.size() + " matching events within " + a.window().toSeconds() + " seconds (" + labels + ").",
                    queue.getFirst().event().getKey().timestamp(), now, queue.size(),
                    queue.stream().limit(DetectionService.MAX_EVIDENCE).map(DetectionContext.Entry::reference).toList()));
                lastAlert.put(key, now);
            }
        }
    }
}
