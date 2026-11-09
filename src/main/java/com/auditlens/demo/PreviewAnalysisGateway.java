package com.auditlens.demo;

import com.auditlens.api.*;
import com.auditlens.model.AuditRecord;
import com.auditlens.model.EventKey;
import com.auditlens.service.EventAssembler;
import com.auditlens.service.EventClassifier;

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
 * Reading remains a preview subset; assembly and classification use the production module.
 */
public final class PreviewAnalysisGateway implements AnalysisGateway {
    private static final long MAX_BYTES = 64L * 1024 * 1024;
    private static final int MAX_LINES = 200_000;
    private static final Pattern HEADER = Pattern.compile(
        "^(?:node=(\\S+)\\s+)?type=([A-Z0-9_]+)\\s+msg=audit\\((\\d+)\\.(\\d{1,9}):(\\d+)\\):\\s*(.*)$");
    private static final Pattern FIELD = Pattern.compile("([A-Za-z_][A-Za-z0-9_\\[\\]]*)=(?:\"([^\"]*)\"|'([^']*)'|(\\S+))");
    private static final Set<String> AUTH = Set.of("USER_AUTH", "USER_ACCT", "USER_LOGIN", "LOGIN");
    private final EventAssembler assembler = new EventAssembler(new EventClassifier());

    @Override public String modeLabel() { return "Event processing / preview reader"; }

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
        var records = new ArrayList<AuditRecord>();
        var issues = new ArrayList<ParseIssue>();
        int lines = 0, blanks = 0;
        for (String raw; (raw = reader.readLine()) != null;) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Import interrupted");
            lines++;
            if (lines > MAX_LINES) throw new IOException("Preview imports are limited to 200,000 lines.");
            String headerText = lines == 1 && raw.startsWith("\uFEFF") ? raw.substring(1) : raw;
            if (headerText.isBlank()) { blanks++; continue; }
            var header = HEADER.matcher(headerText);
            if (!header.matches()) {
                issues.add(new ParseIssue(lines, "Expected raw type=… msg=audit(seconds.fraction:serial): record", raw));
                continue;
            }
            try {
                var nanos = (header.group(4) + "000000000").substring(0, 9);
                var timestamp = Instant.ofEpochSecond(Long.parseLong(header.group(3)), Long.parseLong(nanos));
                var key = new EventKey(header.group(1), timestamp, Long.parseLong(header.group(5)));
                records.add(new AuditRecord(header.group(2), key, fields(header.group(2), header.group(6)), raw, lines));
            } catch (IllegalArgumentException | java.time.DateTimeException ex) {
                issues.add(new ParseIssue(lines, "Invalid audit timestamp or event serial", raw));
            }
            if (lines % 512 == 0) progress.accept(new Progress(-1, "Read " + lines + " lines…"));
        }
        progress.accept(new Progress(-1, "Reconstructing events…"));
        var events = assembler.assemble(records);
        progress.accept(new Progress(1, "Ready"));
        return new ImportSession(name, source, events, issues, lines, blanks, demo);
    }

    private Map<String, String> fields(String type, String tail) {
        var result = new LinkedHashMap<String, String>();
        var ambiguous = new HashSet<String>();
        var matcher = FIELD.matcher(tail);
        while (matcher.find()) {
            var value = matcher.group(2) != null ? matcher.group(2) :
                matcher.group(3) != null ? matcher.group(3) : matcher.group(4);
            if (result.putIfAbsent(matcher.group(1), value) != null) ambiguous.add(matcher.group(1));
        }
        // Common USER_AUTH msg='op=… acct="…" res=failed' envelope.
        if (AUTH.contains(type) && result.containsKey("msg") && !ambiguous.contains("msg")) {
            var nested = FIELD.matcher(result.get("msg"));
            while (nested.find()) {
                String value = nested.group(2) != null ? nested.group(2) : nested.group(3) != null ? nested.group(3) : nested.group(4);
                if (result.putIfAbsent(nested.group(1), value) != null) ambiguous.add(nested.group(1));
            }
        }
        // Never promote an ambiguous repeated result to authoritative evidence.
        // Repeated identity fields retain the preview's first-value convention.
        if (ambiguous.contains("success")) result.remove("success");
        if (ambiguous.contains("res")) result.remove("res");
        return result;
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
