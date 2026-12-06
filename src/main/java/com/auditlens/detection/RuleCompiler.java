package com.auditlens.detection;

import com.auditlens.model.AuditEvent;
import java.util.*;
import java.util.function.Predicate;
import static com.auditlens.detection.Rules.*;

/** Compiles configuration once; evaluation never interprets YAML. */
public final class RuleCompiler {
    public record CompiledRuleSet(RuleSet source, List<DetectionRule> rules) {
        public CompiledRuleSet { Objects.requireNonNull(source); rules = List.copyOf(rules); }
    }
    public CompiledRuleSet compile(RuleSet source) {
        return new CompiledRuleSet(source, source.rules().stream().filter(Definition::enabled).map(d -> {
            Predicate<AuditEvent> predicate = predicate(d.match());
            return d.aggregation().isPresent() ? (DetectionRule) new ThresholdRule(d, predicate) : new EventMatchRule(d, predicate);
        }).toList());
    }
    private Predicate<AuditEvent> predicate(Match match) {
        var predicates = match.conditions().stream().map(this::condition).toList();
        return event -> match.all() ? predicates.stream().allMatch(p -> p.test(event))
            : predicates.stream().anyMatch(p -> p.test(event));
    }
    private Predicate<AuditEvent> condition(Condition c) {
        return event -> {
            var actual = DetectionContext.values(event, c.field());
            if (c.operator() == Operator.EXISTS) return !actual.isEmpty() == Boolean.parseBoolean(c.values().getFirst());
            return actual.stream().anyMatch(value -> switch (c.operator()) {
                case EQUALS -> value.equals(c.values().getFirst());
                case CONTAINS -> value.contains(c.values().getFirst());
                case STARTS_WITH -> value.startsWith(c.values().getFirst());
                case IN -> c.values().contains(value);
                case EXISTS -> throw new IllegalStateException();
            });
        };
    }
}
