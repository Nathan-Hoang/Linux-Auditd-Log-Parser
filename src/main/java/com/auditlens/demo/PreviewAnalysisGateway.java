package com.auditlens.demo;

import com.auditlens.api.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Small, replaceable preview provider so the UI runs before teammates finish their
 * modules. Supports raw text records only; preserves evidence without decoding
 * hex strings, resolving UIDs, interpreting syscall numbers or making threat verdicts.
 * This is not the final domain/parser implementation.
 */
public final class PreviewAnalysisGateway implements AnalysisGateway {
    private static final long MAX_BYTES = 64L * 1024 * 1024;
    private static final int MAX_LINES = 200_000;
    private static final Pattern HEADER = Pattern.compile(
        "^(?:node=(\\S+)\\s+)?type=([A-Z0-9_]+)\\s+msg=audit\\((\\d+)\\.(\\d{1,9}):(\\d+)\\):\\s*(.*)$");
    private static final Pattern FIELD = Pattern.compile("([A-Za-z_][A-Za-z0-9_\\[\\]]*)=(?:\"([^\"]*)\"|'([^']*)'|(\\S+))");
    private static final Set<String> AUTH = Set.of("USER_AUTH", "USER_ACCT", "USER_LOGIN", "LOGIN");
    private static final Set<String> SYSTEM = Set.of("SYSTEM_BOOT", "SYSTEM_SHUTDOWN", "SERVICE_START", "SERVICE_STOP");

    private record Parsed(EventKey key, RecordRow row, Map<String, String> fields) { }

    @Override public String modeLabel() { return "Preview provider"; }

    @Override public ImportSession load(Path path, Consumer<Progress> progress) throws IOException {
        if (!Files.isRegularFile(path)) throw new IOException("Choose a readable, regular log file.");
        if (Files.size(path) > MAX_BYTES) throw new IOException("Preview imports are limited to 64 MiB. Choose a smaller log.");
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return read(reader, path.getFileName().toString(), path.toAbsolutePath().toString(), false, progress);
        }
    }

    @Override public ImportSession demo(Consumer<Progress> progress) throws IOException {
        var stream = getClass().getResourceAsStream("/com/auditlens/demo/demo-audit.log");
        if (stream == null) throw new IOException("The bundled demonstration log is missing.");
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            return read(reader, "demo-audit.log", "Bundled synthetic dataset · no live endpoint", true, progress);
        }
    }

    private ImportSession read(BufferedReader reader, String name, String source, boolean demo,
                               Consumer<Progress> progress) throws IOException {
        progress.accept(new Progress(-1, "Reading audit records…"));
        var groups = new LinkedHashMap<EventKey, List<Parsed>>();
        var issues = new ArrayList<ParseIssue>();
        int lines = 0, blanks = 0;
        for (String raw; (raw = reader.readLine()) != null;) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Import interrupted");
            lines++;
            if (lines > MAX_LINES) throw new IOException("Preview imports are limited to 200,000 lines.");
            if (lines == 1 && raw.startsWith("\uFEFF")) raw = raw.substring(1);
            if (raw.isBlank()) { blanks++; continue; }
            var header = HEADER.matcher(raw);
            if (!header.matches()) {
                issues.add(new ParseIssue(lines, "Expected raw type=… msg=audit(seconds.fraction:serial): record", raw));
                continue;
            }
            try {
                var nanos = (header.group(4) + "000000000").substring(0, 9);
                var timestamp = Instant.ofEpochSecond(Long.parseLong(header.group(3)), Long.parseLong(nanos));
                var key = new EventKey(header.group(1), timestamp, Long.parseLong(header.group(5)));
                var parsed = new Parsed(key, new RecordRow(lines, header.group(2), raw), fields(header.group(6)));
                groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(parsed);
            } catch (IllegalArgumentException | java.time.DateTimeException ex) {
                issues.add(new ParseIssue(lines, "Invalid audit timestamp or event serial", raw));
            }
            if (lines % 512 == 0) progress.accept(new Progress(-1, "Read " + lines + " lines…"));
        }
        progress.accept(new Progress(-1, "Reconstructing events…"));
        var events = new ArrayList<EventRow>();
        for (var group : groups.values()) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Import interrupted");
            events.add(classify(group));
        }
        events.sort(Comparator.comparing((EventRow e) -> e.key().timestamp())
            .thenComparingLong(e -> e.key().serial()).thenComparing(e -> e.key().node()));
        progress.accept(new Progress(1, "Ready"));
        return new ImportSession(name, source, events, issues, lines, blanks, demo);
    }

    private Map<String, String> fields(String tail) {
        var result = new LinkedHashMap<String, String>();
        var matcher = FIELD.matcher(tail);
        while (matcher.find()) {
            var value = matcher.group(2) != null ? matcher.group(2) :
                matcher.group(3) != null ? matcher.group(3) : matcher.group(4);
            result.putIfAbsent(matcher.group(1), value);
        }
        // Common USER_AUTH msg='op=… acct="…" res=failed' envelope.
        if (result.containsKey("msg")) {
            var nested = FIELD.matcher(result.get("msg"));
            while (nested.find()) result.putIfAbsent(nested.group(1),
                nested.group(2) != null ? nested.group(2) : nested.group(3) != null ? nested.group(3) : nested.group(4));
        }
        return result;
    }

    private EventRow classify(List<Parsed> records) {
        var types = new LinkedHashSet<String>();
        var all = new LinkedHashMap<String, String>();
        var paths = new ArrayList<String>();
        var outcomes = EnumSet.noneOf(EventOutcome.class);
        for (var record : records) {
            String type = record.row.type();
            types.add(type); record.fields.forEach(all::putIfAbsent);
            if (type.equals("PATH") && record.fields.containsKey("name")) paths.add(record.fields.get("name"));
            String status = type.equals("SYSCALL") ? record.fields.get("success") :
                AUTH.contains(type) || SYSTEM.contains(type) ? record.fields.get("res") : null;
            if (status != null) switch (status.toLowerCase(Locale.ROOT)) {
                case "yes", "success" -> outcomes.add(EventOutcome.SUCCESS);
                case "no", "failed", "failure" -> outcomes.add(EventOutcome.FAILURE);
                default -> { }
            }
        }
        EventCategory category = types.contains("EXECVE") ? EventCategory.EXECUTION :
            types.stream().anyMatch(AUTH::contains) ? EventCategory.AUTHENTICATION :
            types.stream().anyMatch(SYSTEM::contains) ? EventCategory.SYSTEM :
            types.contains("PATH") ? EventCategory.FILE_SYSTEM : EventCategory.OTHER;
        var outcome = outcomes.size() == 1 ? outcomes.iterator().next() : EventOutcome.UNKNOWN;
        String process = all.getOrDefault("exe", all.getOrDefault("comm", "Unknown"));
        String user = all.getOrDefault("acct", all.containsKey("uid") ? "uid:" + all.get("uid") : "Unknown");
        var details = new LinkedHashMap<String, String>();
        details.put("Record types", String.join(" · ", types));
        details.put("Executable", process);
        if (all.containsKey("uid")) details.put("UID", all.get("uid"));
        if (all.containsKey("auid")) details.put("Audit UID", all.get("auid"));
        if (all.containsKey("pid")) details.put("PID", all.get("pid"));
        if (all.containsKey("ppid")) details.put("Parent PID", all.get("ppid"));
        if (all.containsKey("addr")) details.put("Source address", all.get("addr"));
        if (all.containsKey("terminal")) details.put("Terminal", all.get("terminal"));
        if (all.containsKey("cwd")) details.put("Working directory", all.get("cwd"));
        if (!paths.isEmpty()) details.put("Paths", String.join("\n", paths));
        if (all.containsKey("unit")) details.put("Service", all.get("unit"));
        var args = new ArrayList<String>();
        for (var record : records) if (record.row.type().equals("EXECVE"))
            for (int i = 0; i < 128 && record.fields.containsKey("a" + i); i++) args.add(record.fields.get("a" + i));
        if (!args.isEmpty()) details.put("Command (preview)", String.join(" ", args));
        if (outcomes.size() > 1) details.put("Outcome note", "Conflicting explicit results; outcome left Unknown");
        String summary = switch (category) {
            case EXECUTION -> "Executed " + process;
            case AUTHENTICATION -> "Authentication-related activity for " + user;
            case FILE_SYSTEM -> paths.isEmpty() ? "File-related activity" : paths.getFirst();
            case SYSTEM -> all.containsKey("unit") ? "Service activity · " + all.get("unit") : String.join(", ", types);
            case OTHER -> "Audit record · " + String.join(", ", types);
        };
        return new EventRow(records.getFirst().key, category, outcome, user, process, summary,
            records.stream().map(Parsed::row).toList(), details);
    }

    @Override public List<EventRow> search(List<EventRow> events, EventFilter filter) {
        String needle = filter.text().toLowerCase(Locale.ROOT);
        return events.stream().filter(e -> filter.category() == null || e.category() == filter.category())
            .filter(e -> filter.outcome() == null || e.outcome() == filter.outcome())
            .filter(e -> needle.isEmpty() || searchableText(e).contains(needle)).toList();
    }
    private String searchableText(EventRow e) {
        return (e.key().display() + " " + e.user() + " " + e.process() + " " + e.summary() +
            " " + e.fields() + " " + e.rawText()).toLowerCase(Locale.ROOT);
    }
    @Override public SessionStatistics statistics(ImportSession session) { return SessionStatistics.from(session); }
}
