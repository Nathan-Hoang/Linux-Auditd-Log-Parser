package com.auditlens.detection;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RuleLibraryTest {
    @TempDir Path directory;
    private String rule(String id) {
        return "version: 1\nrules:\n  - id: " + id + "\n    name: Example\n    severity: medium\n    match:\n      all:\n"
            + "        - {field: executable, operator: starts_with, value: '/tmp/'}\n";
    }
    @Test void emptyCreateEditRestartDeleteLastFile() throws Exception {
        var library = new FileRuleLibrary(directory); var empty = library.refresh();
        assertTrue(empty.healthy()); assertTrue(empty.compiled().isEmpty());
        var created = library.save("example.yaml", rule("one"), empty.revision(), true);
        assertEquals(1, created.compiled().orElseThrow().rules().size());
        assertEquals(rule("one"), Files.readString(directory.resolve("example.yaml")));
        var edited = library.save("example.yaml", rule("two"), created.revision(), false);
        assertNotEquals(created.revision(), edited.revision());
        var restarted = new FileRuleLibrary(directory).refresh();
        assertEquals(edited.revision(), restarted.revision());
        assertEquals("two", restarted.compiled().orElseThrow().source().rules().getFirst().id());
        var removed = library.delete("example.yaml", restarted.revision());
        assertTrue(removed.healthy()); assertTrue(removed.documents().isEmpty()); assertTrue(removed.compiled().isEmpty());
        assertFalse(Files.exists(directory.resolve("example.yaml")));
    }
    @Test void droppedFilesHaveStableOrderAndCombinedValidation() throws Exception {
        Files.writeString(directory.resolve("z.yml"), rule("z"));
        Files.writeString(directory.resolve("a.yaml"), rule("a"));
        Files.writeString(directory.resolve("ignored.txt"), "not yaml");
        var library = new FileRuleLibrary(directory); var snapshot = library.refresh();
        assertEquals(List.of("a.yaml", "z.yml"), snapshot.documents().stream().map(RuleLibrary.Document::name).toList());
        assertEquals(List.of("a", "z"), snapshot.compiled().orElseThrow().rules().stream().map(DetectionRule::id).toList());
        var refreshed = library.refresh();
        assertEquals(snapshot.revision(), refreshed.revision());
        assertEquals(snapshot.documents(), refreshed.documents());
        assertEquals(snapshot.compiled().orElseThrow().source(), refreshed.compiled().orElseThrow().source());
    }
    @Test void invalidSaveAndDuplicateIdsNeverReplaceExistingFile() throws Exception {
        var library = new FileRuleLibrary(directory); var snapshot = library.refresh();
        snapshot = library.save("one.yaml", rule("one"), snapshot.revision(), true);
        String revision = snapshot.revision();
        assertThrows(java.io.IOException.class, () -> library.save("one.yaml", "broken: [", revision, false));
        assertEquals(rule("one"), Files.readString(directory.resolve("one.yaml")));
        assertThrows(java.io.IOException.class, () -> library.save("two.yaml", rule("one"), revision, true));
        assertFalse(Files.exists(directory.resolve("two.yaml")));
        assertEquals(revision, library.refresh().revision());
        try (var files = Files.list(directory)) { assertEquals(1, files.count()); }
    }
    @Test void staleSaveAndDeleteKeepExternalChanges() throws Exception {
        var library = new FileRuleLibrary(directory); var before = library.refresh();
        before = library.save("one.yaml", rule("one"), before.revision(), true);
        String stale = before.revision();
        Files.writeString(directory.resolve("one.yaml"), rule("external"));
        assertThrows(java.io.IOException.class, () -> library.save("one.yaml", rule("editor"), stale, false));
        assertThrows(java.io.IOException.class, () -> library.delete("one.yaml", stale));
        assertEquals(rule("external"), Files.readString(directory.resolve("one.yaml")));
        var current = library.refresh();
        Files.writeString(directory.resolve("dropped.yaml"), rule("drop"));
        assertThrows(java.io.IOException.class, () -> library.save("new.yaml", rule("new"), current.revision(), true));
    }
    @Test void invalidDroppedFileDisablesWholeLibraryAndCanBeRepaired() throws Exception {
        var library = new FileRuleLibrary(directory);
        Files.writeString(directory.resolve("good.yaml"), rule("good"));
        Files.writeString(directory.resolve("bad.yaml"), "version: 99\nrules: []\n");
        Files.writeString(directory.resolve("bad2.yaml"), "wrong: true\n");
        var snapshot = library.refresh();
        assertFalse(snapshot.healthy()); assertTrue(snapshot.compiled().isEmpty()); assertEquals(3, snapshot.documents().size());
        assertTrue(snapshot.documents().stream().filter(d -> d.name().equals("bad.yaml")).findFirst().orElseThrow().yaml().contains("99"));
        // Multiple bad files can be repaired independently; no partially valid ruleset is activated.
        snapshot = library.save("bad.yaml", rule("repaired"), snapshot.revision(), false);
        assertFalse(snapshot.healthy()); assertTrue(snapshot.compiled().isEmpty());
        snapshot = library.delete("bad2.yaml", snapshot.revision());
        assertTrue(snapshot.healthy()); assertEquals(2, snapshot.compiled().orElseThrow().rules().size());
    }
    @Test void droppedDuplicateIdsDisableUntilRemoved() throws Exception {
        var library = new FileRuleLibrary(directory);
        Files.writeString(directory.resolve("a.yaml"), rule("same"));
        Files.writeString(directory.resolve("b.yml"), rule("same"));
        var bad = library.refresh(); assertFalse(bad.healthy());
        assertTrue(bad.problems().getFirst().contains("Duplicate rule id"));
        var repaired = library.delete("b.yml", bad.revision()); assertTrue(repaired.healthy());
    }
    @Test void filenameCollisionTraversalAndMissingFilesAreRejected() throws Exception {
        var library = new FileRuleLibrary(directory); var before = library.refresh();
        for (String name : List.of("../escape.yaml", "sub/file.yaml", "C:\\escape.yaml", "file.txt", "..yaml"))
            assertThrows(java.io.IOException.class, () -> library.save(name, rule("one"), before.revision(), true));
        var saved = library.save("one.yaml", rule("one"), before.revision(), true);
        assertThrows(java.io.IOException.class, () -> library.save("ONE.YAML", rule("two"), saved.revision(), true));
        assertThrows(java.io.IOException.class, () -> library.save("missing.yaml", rule("two"), saved.revision(), false));
        assertThrows(java.io.IOException.class, () -> library.delete("missing.yaml", saved.revision()));
    }
    @Test void invalidUtf8AndOversizeFilesAreVisibleAsErrors() throws Exception {
        Files.write(directory.resolve("encoding.yaml"), new byte[] {(byte)0xC3, (byte)0x28});
        Files.writeString(directory.resolve("big.yml"), "x".repeat(YamlRuleLoader.MAX_BYTES + 1));
        var snapshot = new FileRuleLibrary(directory).refresh();
        assertFalse(snapshot.healthy()); assertEquals(2, snapshot.documents().size());
        assertTrue(snapshot.documents().stream().allMatch(d -> d.problem() != null));
    }
    @Test void totalRuleLimitAppliesAcrossFiles() throws Exception {
        var library = new FileRuleLibrary(directory);
        StringBuilder yaml = new StringBuilder("version: 1\nrules:\n");
        for (int i = 0; i < 100; i++) yaml.append(rule("id-" + i).substring("version: 1\nrules:\n".length()));
        var full = library.save("full.yaml", yaml.toString(), library.refresh().revision(), true);
        assertThrows(java.io.IOException.class, () -> library.save("extra.yaml", rule("extra"), full.revision(), true));
        Files.writeString(directory.resolve("extra.yaml"), rule("extra"));
        assertFalse(library.refresh().healthy());
    }
    @Test void parserInMemoryAndPathBoundariesAgree() throws Exception {
        var file = directory.resolve("example.yaml"); Files.writeString(file, rule("one"));
        var loader = new YamlRuleLoader();
        assertEquals(loader.load(file), loader.parse(file.toAbsolutePath().toString(), rule("one").getBytes(StandardCharsets.UTF_8)));
    }
}
