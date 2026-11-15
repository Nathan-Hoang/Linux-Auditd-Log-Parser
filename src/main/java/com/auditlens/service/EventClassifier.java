package com.auditlens.service;

import com.auditlens.model.*;
import java.util.*;
import java.util.regex.Pattern;

/** Coarse MVP taxonomy, not a security verdict or an event-completeness detector. */
public final class EventClassifier {
    private static final Set<String> AUTH = Set.of("USER_AUTH", "USER_ACCT", "USER_LOGIN", "LOGIN");
    private static final Set<String> SYSTEM = Set.of("SYSTEM_BOOT", "SYSTEM_SHUTDOWN", "SERVICE_START", "SERVICE_STOP");
    private static final Pattern ARG = Pattern.compile("a(0|[1-9][0-9]*)");

    public AuditEvent classify(List<AuditRecord> records) {
        records = List.copyOf(records);
        if (records.isEmpty()) throw new IllegalArgumentException("Classifier needs a nonempty group");
        var key = records.getFirst().key();
        var types = new LinkedHashSet<String>();
        var outcomes = EnumSet.noneOf(EventOutcome.class);
        var details = new LinkedHashMap<String, String>();
        var paths = new ArrayList<String>();
        for (var record : records) {
            EventAssembler.checkInterrupted();
            if (!key.equals(record.key())) throw new IllegalArgumentException("Classifier needs one event key");
            types.add(record.recordType());
            var result = explicitOutcome(record);
            if (result != EventOutcome.UNKNOWN) outcomes.add(result);
            if (record.recordType().equals("PATH") && record.getField("name") != null)
                paths.add(record.getField("name"));
        }
        EventOutcome outcome = outcomes.size() == 1 ? outcomes.iterator().next() : EventOutcome.UNKNOWN;
        details.put("Record types", String.join(" · ", types));
        if (outcomes.size() > 1) details.put("Outcome note", "Conflicting explicit results; outcome left Unknown");

        // Prefer the record type that defines a field; never flatten unrelated records first.
        String executable = first(records, Set.of("SYSCALL"), "exe");
        if (executable.isEmpty()) executable = first(records, AUTH, "exe");
        if (executable.isEmpty()) executable = first(records, Set.of("SYSCALL"), "comm");
        String uid = first(records, Set.of("SYSCALL"), "uid");
        if (uid.isEmpty()) uid = first(records, AUTH, "uid");
        String account = first(records, AUTH, "acct");
        String user = account.isEmpty() ? (uid.isEmpty() ? "" : "uid:" + uid) : account;
        put(details, "Executable", executable); put(details, "UID", uid); put(details, "Account", account);
        put(details, "Audit UID", first(records, Set.of("SYSCALL"), "auid"));
        put(details, "PID", first(records, Set.of("SYSCALL"), "pid"));
        put(details, "Parent PID", first(records, Set.of("SYSCALL"), "ppid"));
        put(details, "Source address", first(records, AUTH, "addr"));
        put(details, "Terminal", first(records, AUTH, "terminal"));
        put(details, "Working directory", first(records, Set.of("CWD"), "cwd"));
        put(details, "Service", first(records, SYSTEM, "unit"));
        if (!paths.isEmpty()) details.put("Paths", String.join("\n", paths));

        if (types.contains("EXECVE")) {
            put(details, "Command", command(records));
            details.put("Command note", "Best effort arguments; original quoting and encoded/chunked values are not reconstructed");
            return new ExecutionEvent(records, outcome, user, executable, details);
        }
        if (types.stream().anyMatch(AUTH::contains)) {
            details.put("Action", actions(records, AUTH));
            return new AuthenticationEvent(records, outcome, user, executable, details);
        }
        if (types.stream().anyMatch(SYSTEM::contains)) {
            details.put("Action", actions(records, SYSTEM));
            return new SystemEvent(records, outcome, user, executable, details);
        }
        if (types.contains("PATH")) return new FileSystemEvent(records, outcome, user, executable, details, paths);
        return new GenericAuditEvent(records, outcome, user, executable, details);
    }

    private EventOutcome explicitOutcome(AuditRecord record) {
        String value;
        if (record.recordType().equals("SYSCALL")) {
            value = record.getField("success");
            if (value == null) return EventOutcome.UNKNOWN;
            return switch (value.toLowerCase(Locale.ROOT)) {
                case "yes" -> EventOutcome.SUCCESS;
                case "no" -> EventOutcome.FAILURE;
                default -> EventOutcome.UNKNOWN;
            };
        }
        if (!AUTH.contains(record.recordType()) && !SYSTEM.contains(record.recordType())) return EventOutcome.UNKNOWN;
        value = record.getField("res");
        if (value == null) return EventOutcome.UNKNOWN;
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "success" -> EventOutcome.SUCCESS;
            case "failed", "failure" -> EventOutcome.FAILURE;
            default -> EventOutcome.UNKNOWN;
        };
    }

    private String first(List<AuditRecord> records, Set<String> types, String field) {
        for (var record : records) if (types.contains(record.recordType())) {
            String value = record.getField(field);
            if (value != null && !value.isBlank()) return value;
        }
        return "";
    }
    private String actions(List<AuditRecord> records, Set<String> types) {
        var actions = new LinkedHashSet<String>();
        for (var record : records) if (types.contains(record.recordType())) {
            String operation = record.getField("op");
            actions.add(record.recordType() + (operation == null || operation.isBlank() ? "" : " (" + operation + ")"));
        }
        return String.join(" · ", actions);
    }
    private String command(List<AuditRecord> records) {
        var args = new TreeMap<Integer, String>();
        for (var record : records) if (record.recordType().equals("EXECVE")) {
            for (var field : record.fields().entrySet()) if (ARG.matcher(field.getKey()).matches()) {
                try { args.putIfAbsent(Integer.parseInt(field.getKey().substring(1)), field.getValue()); }
                catch (NumberFormatException ignored) { /* Unsupported index remains in raw evidence. */ }
            }
        }
        // Stop at a missing index; do not join a tail that would hide an argument gap.
        var command = new ArrayList<String>();
        for (int i = 0; i < args.size() && args.containsKey(i); i++) command.add(args.get(i));
        return String.join(" ", command);
    }
    private void put(Map<String, String> fields, String name, String value) {
        if (!value.isEmpty()) fields.put(name, value);
    }
}
