package com.auditlens.integration;

import com.auditlens.api.AnalysisGateway;
import com.auditlens.api.EventFilter;
import com.auditlens.api.EventRow;
import com.auditlens.api.ImportSession;
import com.auditlens.api.ParseIssue;
import com.auditlens.api.SessionStatistics;
import com.auditlens.parser.AuditdLogParser;
import com.auditlens.parser.LogParser;
import com.auditlens.parser.ParseResult;
import com.auditlens.service.EventAssembler;
import com.auditlens.service.EventClassifier;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** Real parser, event processing and domain queries; active storage belongs to the controller. */
public final class IntegratedAnalysisGateway implements AnalysisGateway {
    private static final long MAX_BYTES = 64L * 1024 * 1024;
    private static final int MAX_LINES = 200_000;
    private final LogParser parser;
    private final EventAssembler assembler;
    private final SessionQueries queries;

    public IntegratedAnalysisGateway() {
        this(new AuditdLogParser(), new EventAssembler(new EventClassifier()), new SessionQueries());
    }

    public IntegratedAnalysisGateway(LogParser parser, EventAssembler assembler, SessionQueries queries) {
        this.parser = Objects.requireNonNull(parser);
        this.assembler = Objects.requireNonNull(assembler);
        this.queries = Objects.requireNonNull(queries);
    }

    @Override public ImportSession load(Path path, Consumer<Progress> progress) throws IOException {
        Objects.requireNonNull(path);
        Objects.requireNonNull(progress);
        if (!Files.isRegularFile(path)) throw new IOException("Choose a readable, regular log file.");
        if (Files.size(path) > MAX_BYTES) throw new IOException("GUI imports are limited to 64 MiB. Choose a smaller log.");
        progress.accept(new Progress(-1, "Parsing audit records…"));
        return complete(parser.parse(path), path.getFileName().toString(), path.toAbsolutePath().toString(), false, progress);
    }

    @Override public ImportSession demo(Consumer<Progress> progress) throws IOException {
        Objects.requireNonNull(progress);
        // Keep LogParser's Path contract: the bundled fixture uses exactly the same parser as Open.
        try (var input = getClass().getResourceAsStream("/com/auditlens/demo/demo-audit.log")) {
            if (input == null) throw new IOException("The bundled demonstration log is missing.");
            var temporary = Files.createTempFile("auditd-parser-demo-", ".log");
            try {
                Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
                progress.accept(new Progress(-1, "Parsing demonstration records…"));
                return complete(parser.parse(temporary), "demo-audit.log", "Bundled synthetic dataset", true, progress);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
    }

    private ImportSession complete(ParseResult parsed, String name, String source, boolean demo,
                                   Consumer<Progress> progress) throws IOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Import interrupted");
        if (parsed.totalLines() > MAX_LINES) throw new IOException("GUI imports are limited to 200,000 lines.");
        progress.accept(new Progress(-1, "Reconstructing events…"));
        var events = assembler.assemble(parsed.records());
        var issues = parsed.errors().stream()
            .map(error -> new ParseIssue(error.lineNumber(), error.message(), error.rawLine())).toList();
        var result = new ImportSession(name, source, events, issues, parsed.totalLines(), parsed.ignoredBlankLines(), demo);
        progress.accept(new Progress(1, "Ready"));
        return result;
    }

    @Override public List<EventRow> search(ImportSession session, EventFilter filter) { return queries.search(session, filter); }
    @Override public SessionStatistics statistics(ImportSession session) { return queries.statistics(session); }
    @Override public String modeLabel() { return "Auditd parser · event processing · domain queries"; }
}
