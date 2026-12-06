package com.auditlens.detection;

import com.auditlens.model.AuditEvent;
import java.util.List;
import java.util.function.Predicate;

/** One finding per matching event occurrence. */
public final class EventMatchRule implements DetectionRule {
    private final Rules.Definition definition;
    private final Predicate<AuditEvent> predicate;
    EventMatchRule(Rules.Definition definition, Predicate<AuditEvent> predicate) { this.definition = definition; this.predicate = predicate; }
    @Override public String id() { return definition.id(); }
    @Override public void evaluate(DetectionContext context, FindingSink sink) {
        for (var e : context.events()) {
            DetectionContext.checkCancelled();
            if (predicate.test(e.event())) sink.emit(new Finding(id(), definition.name(), definition.severity(),
                definition.description() + " Matched event #" + e.event().getKey().serial() + ".",
                e.event().getKey().timestamp(), e.event().getKey().timestamp(), 1, List.of(e.reference())));
        }
    }
}
