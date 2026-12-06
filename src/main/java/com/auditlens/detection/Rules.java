package com.auditlens.detection;

import java.time.Duration;
import java.util.*;

/** Immutable, validated vocabulary shared by the YAML boundary and rule compiler. */
public final class Rules {
    private Rules() { }
    public enum Severity { LOW, MEDIUM, HIGH }
    public enum Field { CATEGORY, OUTCOME, HOST, ACCOUNT, UID, EXECUTABLE, COMMAND, PATH, PID, PPID }
    public enum Operator { EQUALS, CONTAINS, STARTS_WITH, IN, EXISTS }
    public record Condition(Field field, Operator operator, List<String> values) {
        public Condition {
            Objects.requireNonNull(field); Objects.requireNonNull(operator); values = List.copyOf(values);
            if (values.isEmpty() || (operator != Operator.IN && values.size() != 1))
                throw new IllegalArgumentException("Invalid condition values");
            if (operator == Operator.EXISTS && !Set.of("true", "false").contains(values.getFirst()))
                throw new IllegalArgumentException("exists requires a boolean");
        }
    }
    public record Match(boolean all, List<Condition> conditions) {
        public Match {
            conditions = List.copyOf(conditions);
            if (conditions.isEmpty() || conditions.size() > 32) throw new IllegalArgumentException("Use 1–32 conditions");
        }
    }
    public record Aggregation(List<Field> groupBy, Duration window, int threshold, Duration cooldown) {
        public Aggregation {
            groupBy = List.copyOf(groupBy); Objects.requireNonNull(window); Objects.requireNonNull(cooldown);
            if (groupBy.isEmpty() || new HashSet<>(groupBy).size() != groupBy.size()
                    || !Set.of(Field.HOST, Field.ACCOUNT, Field.UID).containsAll(groupBy))
                throw new IllegalArgumentException("group_by requires distinct host, account or uid fields");
            if (window.isNegative() || window.isZero() || window.compareTo(Duration.ofDays(1)) > 0
                    || cooldown.isNegative() || cooldown.isZero() || cooldown.compareTo(Duration.ofDays(1)) > 0
                    || threshold < 1 || threshold > 200_000) throw new IllegalArgumentException("Invalid aggregation bounds");
        }
    }
    public record Definition(String id, String name, String description, boolean enabled,
                             Severity severity, Match match, Optional<Aggregation> aggregation) {
        public Definition {
            if (id == null || !id.matches("[a-zA-Z0-9][a-zA-Z0-9_-]{0,79}")) throw new IllegalArgumentException("Invalid rule id");
            if (name == null || name.isBlank()) throw new IllegalArgumentException("Rule name is required");
            Objects.requireNonNull(description); Objects.requireNonNull(severity);
            Objects.requireNonNull(match); Objects.requireNonNull(aggregation);
        }
    }
    public record RuleSet(String source, String sha256, List<Definition> rules) {
        public RuleSet {
            Objects.requireNonNull(source); Objects.requireNonNull(sha256); rules = List.copyOf(rules);
            if (rules.isEmpty() || rules.size() > 100) throw new IllegalArgumentException("Use 1–100 rules");
            if (rules.stream().map(Definition::id).distinct().count() != rules.size())
                throw new IllegalArgumentException("Duplicate rule ids");
        }
        public long enabledCount() { return rules.stream().filter(Definition::enabled).count(); }
    }
}
