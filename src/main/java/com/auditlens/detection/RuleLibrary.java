package com.auditlens.detection;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

/** Persistent configuration boundary. Revisions prevent overwriting an externally changed library. */
public interface RuleLibrary {
    record Document(String name, String yaml, String sha256, String problem) {
        @Override public String toString() { return name + (problem == null ? "" : "  [invalid]"); }
    }
    record Snapshot(Path directory, String revision, List<Document> documents,
                    Optional<RuleCompiler.CompiledRuleSet> compiled, List<String> problems) {
        public Snapshot {
            documents = List.copyOf(documents); problems = List.copyOf(problems);
            Objects.requireNonNull(compiled);
        }
        public boolean healthy() { return problems.isEmpty(); }
    }
    Path directory();
    Snapshot refresh() throws IOException;
    Snapshot save(String name, String yaml, String expectedRevision, boolean creating) throws IOException;
    Snapshot delete(String name, String expectedRevision) throws IOException;
}
