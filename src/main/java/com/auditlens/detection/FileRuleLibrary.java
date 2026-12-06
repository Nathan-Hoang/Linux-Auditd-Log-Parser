package com.auditlens.detection;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Local YAML library. No source resources/JARs are modified. File changes use optimistic concurrency. */
public final class FileRuleLibrary implements RuleLibrary {
    private static final int MAX_FILES = 100, MAX_TOTAL_BYTES = 8 * 1_048_576;
    private final Path directory;
    private final YamlRuleLoader loader;
    private final RuleCompiler compiler;
    public FileRuleLibrary(Path directory) { this(directory, new YamlRuleLoader(), new RuleCompiler()); }
    public FileRuleLibrary(Path directory, YamlRuleLoader loader, RuleCompiler compiler) {
        this.directory = directory.toAbsolutePath().normalize();
        this.loader = Objects.requireNonNull(loader); this.compiler = Objects.requireNonNull(compiler);
    }
    public static Path defaultDirectory() {
        return Path.of(System.getProperty("auditlens.rulesDir", "rules")).toAbsolutePath().normalize();
    }
    @Override public Path directory() { return directory; }
    private void prepare() throws IOException {
        if (Files.isSymbolicLink(directory)) throw new IOException("Rule library must be a regular directory, not a symbolic link");
        Files.createDirectories(directory);
    }
    private Path target(String name) throws IOException {
        if (name == null || !name.matches("[A-Za-z0-9][A-Za-z0-9 ._-]{0,99}\\.(?i:yaml|yml)")
                || name.contains("..")) throw new IOException("Use a simple .yaml or .yml filename (letters, numbers, spaces, dots, - or _)");
        var path = directory.resolve(name).normalize();
        if (!path.getParent().equals(directory) || Files.isSymbolicLink(path)) throw new IOException("Invalid library path or symbolic link: " + name);
        return path;
    }
    @Override public synchronized Snapshot refresh() throws IOException {
        prepare();
        var contents = new TreeMap<String, byte[]>();
        var failures = new TreeMap<String, String>();
        int total = 0;
        try (var files = Files.list(directory)) {
            var names = files.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.ya?ml"))
                .sorted(Comparator.comparing(p -> p.getFileName().toString())).limit(MAX_FILES + 1).toList();
            if (names.size() > MAX_FILES) throw new IOException("Rule library exceeds 100 YAML files");
            for (var path : names) {
                DetectionContext.checkCancelled();
                String name = path.getFileName().toString();
                try {
                    target(name);
                    if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Not a regular file");
                    try (var input = Files.newInputStream(path)) {
                        byte[] bytes = input.readNBytes(YamlRuleLoader.MAX_BYTES + 1);
                        total += bytes.length;
                        if (total > MAX_TOTAL_BYTES) throw new IOException("Rule library exceeds 8 MiB");
                        contents.put(name, bytes);
                    }
                } catch (IOException ex) { failures.put(name, ex.getMessage()); }
            }
        }
        if (total > MAX_TOTAL_BYTES) throw new IOException("Rule library exceeds 8 MiB");
        return snapshot(contents, failures);
    }
    private Snapshot snapshot(SortedMap<String, byte[]> contents, SortedMap<String, String> failures) {
        var documents = new ArrayList<Document>();
        var definitions = new ArrayList<Rules.Definition>();
        var problems = new ArrayList<String>();
        var owners = new HashMap<String, String>();
        var filenames = new HashSet<String>();
        var revision = digest();
        var names = new TreeSet<String>(); names.addAll(contents.keySet()); names.addAll(failures.keySet());
        for (String name : names) {
            byte[] bytes = contents.get(name);
            String hash = bytes == null ? sha(failures.get(name).getBytes(StandardCharsets.UTF_8)) : sha(bytes);
            // Zero delimiters prevent filename/content concatenation ambiguities.
            revision.update(name.getBytes(StandardCharsets.UTF_8)); revision.update((byte) 0);
            revision.update(hash.getBytes(StandardCharsets.US_ASCII)); revision.update((byte) 0);
            String yaml = "", problem = failures.get(name);
            if (!filenames.add(name.toLowerCase(Locale.ROOT))) problems.add("Filename collision: " + name);
            if (problem == null) {
                try {
                    if (bytes.length > YamlRuleLoader.MAX_BYTES) throw new IOException("File exceeds 1 MiB");
                    yaml = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
                    var parsed = loader.parse(directory.resolve(name).toString(), bytes);
                    for (var rule : parsed.rules()) {
                        var before = owners.putIfAbsent(rule.id(), name);
                        if (before != null) problems.add("Duplicate rule id '" + rule.id() + "' in " + before + " and " + name);
                        definitions.add(rule);
                    }
                } catch (IOException ex) { problem = ex.getMessage(); }
            }
            if (problem != null) problems.add(name + ": " + problem);
            documents.add(new Document(name, yaml, hash, problem));
        }
        if (definitions.size() > 100) problems.add("Combined library exceeds 100 rules");
        String hash = HexFormat.of().formatHex(revision.digest());
        Optional<RuleCompiler.CompiledRuleSet> compiled = Optional.empty();
        if (problems.isEmpty() && !definitions.isEmpty()) compiled = Optional.of(compiler.compile(new Rules.RuleSet(directory.toString(), hash, definitions)));
        return new Snapshot(directory, hash, documents, compiled, problems);
    }
    @Override public synchronized Snapshot save(String name, String yaml, String expectedRevision, boolean creating) throws IOException {
        prepare(); var path = target(name);
        byte[] bytes = yaml.getBytes(StandardCharsets.UTF_8);
        var parsed = loader.parse(path.toString(), bytes); // Never touch disk for an invalid draft.
        var before = unchanged(expectedRevision);
        var existing = before.documents().stream().filter(d -> d.name().equalsIgnoreCase(name)).findFirst();
        if (creating && existing.isPresent()) throw new IOException("A file with that name already exists. Choose another filename.");
        if (!creating && (existing.isEmpty() || !existing.get().name().equals(name))) throw new IOException("File no longer exists. Refresh the library.");
        var ids = parsed.rules().stream().map(Rules.Definition::id).collect(java.util.stream.Collectors.toSet());
        int total = parsed.rules().size();
        int totalBytes = bytes.length;
        for (var doc : before.documents()) if (!doc.name().equals(name)) {
            if (doc.problem() != null && doc.yaml().isEmpty())
                throw new IOException("Repair or delete unreadable/oversized file " + doc.name() + " before saving another file");
            totalBytes += doc.yaml().getBytes(StandardCharsets.UTF_8).length;
            if (doc.problem() != null) continue; // Permit repairing one file while other files still need repair.
            var other = loader.parse(doc.name(), doc.yaml().getBytes(StandardCharsets.UTF_8));
            total += other.rules().size();
            for (var rule : other.rules()) if (ids.contains(rule.id()))
                throw new IOException("Duplicate rule id '" + rule.id() + "' also occurs in " + doc.name());
        }
        if (total > 100 || totalBytes > MAX_TOTAL_BYTES || (creating && before.documents().size() >= MAX_FILES))
            throw new IOException("Library limit exceeded (100 rules, 100 files or 8 MiB)");
        Path temporary = Files.createTempFile(directory, ".rule-", ".tmp");
        try {
            Files.write(temporary, bytes);
            unchanged(expectedRevision); // Check again after staging; external editors do not take our Java monitor.
            if (creating && Files.exists(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("File appeared externally. Refresh the library.");
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
        return afterChange("Saved " + name);
    }
    @Override public synchronized Snapshot delete(String name, String expectedRevision) throws IOException {
        var path = target(name); var before = unchanged(expectedRevision);
        if (before.documents().stream().noneMatch(d -> d.name().equals(name))) throw new IOException("File no longer exists. Refresh the library.");
        Files.delete(path); return afterChange("Deleted " + name);
    }
    private Snapshot afterChange(String action) {
        try { return refresh(); }
        catch (IOException ex) {
            // The mutation already succeeded. Disable detection instead of incorrectly reporting a failed write.
            return new Snapshot(directory, "unavailable", List.of(), Optional.empty(),
                List.of(action + ", but the library could not be refreshed: " + ex.getMessage() + ". Click Refresh after resolving the problem."));
        }
    }
    private Snapshot unchanged(String revision) throws IOException {
        var current = refresh();
        if (!current.revision().equals(revision)) throw new IOException("Library changed outside this window. Refresh before saving or deleting; your draft is still in the editor.");
        return current;
    }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    private static String sha(byte[] bytes) { return HexFormat.of().formatHex(digest().digest(bytes)); }
}
