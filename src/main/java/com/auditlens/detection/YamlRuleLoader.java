package com.auditlens.detection;

import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.Duration;
import java.util.*;
import static com.auditlens.detection.Rules.*;

/** Strict version-1 schema. No reflection, custom constructors, aliases or executable expressions. */
public final class YamlRuleLoader implements RuleLoader {
    public static final int MAX_BYTES = 1_048_576;
    @Override public RuleSet load(Path path) throws IOException {
        try (var input = Files.newInputStream(path)) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            return parse(path.toAbsolutePath().toString(), bytes);
        }
    }
    /** Same strict validation for an editor draft and an external file. */
    public RuleSet parse(String source, byte[] bytes) throws IOException {
        try {
            if (bytes.length > MAX_BYTES) throw new IOException("Rules file exceeds 1 MiB");
            String yaml = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            var settings = LoadSettings.builder().setAllowDuplicateKeys(false)
                .setMaxAliasesForCollections(0).setCodePointLimit(MAX_BYTES).build();
            // Reject YAML aliases (including scalar aliases), merges and excessive nesting before construction.
            int depth = 0;
            for (var event : new org.snakeyaml.engine.v2.api.lowlevel.Parse(settings).parseString(yaml)) {
                DetectionContext.checkCancelled();
                var kind = event.getEventId().name();
                if (kind.equals("Alias")) throw new IllegalArgumentException("YAML aliases are not supported");
                if (kind.equals("MappingStart") || kind.equals("SequenceStart")) {
                    if (++depth > 12) throw new IllegalArgumentException("YAML nesting exceeds 12 levels");
                } else if (kind.equals("MappingEnd") || kind.equals("SequenceEnd")) depth--;
            }
            var root = mapping(new Load(settings).loadFromString(yaml), "document", Set.of("version", "rules"));
            if (integer(root.get("version"), "version", 1, 1) != 1) throw new IllegalArgumentException("Unsupported version");
            var entries = sequence(root.get("rules"), "rules", 100);
            var rules = new ArrayList<Definition>();
            for (int i = 0; i < entries.size(); i++) {
                DetectionContext.checkCancelled();
                String where = "rules[" + i + "]";
                try { rules.add(rule(entries.get(i), where)); }
                catch (IllegalArgumentException ex) { throw new IllegalArgumentException(where + ": " + ex.getMessage(), ex); }
            }
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            return new RuleSet(source, hash, rules);
        } catch (YamlEngineException | IllegalArgumentException ex) {
            throw new IOException("Invalid rules: " + ex.getMessage(), ex);
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    private Definition rule(Object value, String where) {
        var m = mapping(value, where, Set.of("id", "name", "description", "enabled", "severity", "match", "aggregate"));
        String id = string(m.get("id"), "id");
        var match = mapping(m.get("match"), id + ".match", Set.of("all", "any"));
        if (match.size() != 1) throw new IllegalArgumentException(id + ".match requires exactly one of all or any");
        boolean all = match.containsKey("all");
        var conditions = sequence(match.get(all ? "all" : "any"), id + ".match", 32).stream().map(this::condition).toList();
        Optional<Aggregation> aggregation = Optional.empty();
        if (m.containsKey("aggregate")) {
            var a = mapping(m.get("aggregate"), id + ".aggregate", Set.of("group_by", "window_seconds", "threshold", "cooldown_seconds"));
            aggregation = Optional.of(new Aggregation(sequence(a.get("group_by"), "group_by", 3).stream()
                .map(f -> token(Field.class, f, "group_by")).toList(),
                Duration.ofSeconds(integer(a.get("window_seconds"), "window_seconds", 1, 86400)),
                integer(a.get("threshold"), "threshold", 1, 200_000),
                Duration.ofSeconds(integer(a.get("cooldown_seconds"), "cooldown_seconds", 1, 86400))));
        }
        return new Definition(id, string(m.get("name"), "name"),
            string(m.getOrDefault("description", "Review the matching audit evidence."), "description"),
            bool(m.getOrDefault("enabled", true), "enabled"), token(Severity.class, m.get("severity"), "severity"),
            new Match(all, conditions), aggregation);
    }
    private Condition condition(Object value) {
        var m = mapping(value, "condition", Set.of("field", "operator", "value"));
        var field = token(Field.class, m.get("field"), "field");
        var op = token(Operator.class, m.get("operator"), "operator");
        List<String> values;
        if (op == Operator.EXISTS) values = List.of(Boolean.toString(bool(m.get("value"), "exists.value")));
        else if (op == Operator.IN) values = sequence(m.get("value"), "in.value", 100).stream().map(v -> string(v, "value")).toList();
        else values = List.of(string(m.get("value"), "value"));
        if (field == Field.CATEGORY || field == Field.OUTCOME) {
            if (op != Operator.EXISTS && op != Operator.EQUALS && op != Operator.IN)
                throw new IllegalArgumentException("category/outcome support equals, in or exists");
            if (op != Operator.EXISTS) values = values.stream().map(v -> {
                if (field == Field.CATEGORY) token(com.auditlens.model.EventType.class, v, "category value");
                else token(com.auditlens.model.EventOutcome.class, v, "outcome value");
                return v.toLowerCase(Locale.ROOT);
            }).toList();
        }
        return new Condition(field, op, values);
    }
    private Map<String, Object> mapping(Object v, String where, Set<String> keys) {
        if (!(v instanceof Map<?, ?> m)) throw new IllegalArgumentException(where + " must be a mapping");
        var result = new LinkedHashMap<String, Object>();
        m.forEach((k, value) -> {
            if (!(k instanceof String s) || !keys.contains(s)) throw new IllegalArgumentException(where + ": unknown key " + k);
            result.put((String) k, value);
        });
        return result;
    }
    private List<?> sequence(Object v, String name, int max) {
        if (!(v instanceof List<?> list) || list.isEmpty() || list.size() > max)
            throw new IllegalArgumentException(name + " requires 1–" + max + " entries");
        return list;
    }
    private String string(Object v, String name) {
        if (!(v instanceof String s) || s.isBlank() || s.length() > 4096)
            throw new IllegalArgumentException(name + " requires a nonblank string (quote numeric identifiers)");
        return s;
    }
    private boolean bool(Object v, String name) {
        if (!(v instanceof Boolean b)) throw new IllegalArgumentException(name + " requires true or false");
        return b;
    }
    private int integer(Object v, String name, int min, int max) {
        if (!(v instanceof Number n) || !(n instanceof Integer || n instanceof Long)
                || n.longValue() < min || n.longValue() > max)
            throw new IllegalArgumentException(name + " requires an integer between " + min + " and " + max);
        return n.intValue();
    }
    private <E extends Enum<E>> E token(Class<E> type, Object v, String name) {
        try { return Enum.valueOf(type, string(v, name).toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Unsupported " + name + ": " + v); }
    }
}
