package com.auditlens.service;

import com.auditlens.model.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

public final class EventClassifier {
    private static final Set<String> AUTH_TYPES = Set.of("USER_AUTH", "USER_ACCT", "USER_LOGIN", "LOGIN");
    private static final Set<String> SYSTEM_TYPES = Set.of(
        "SYSTEM_BOOT", "SYSTEM_SHUTDOWN", "SERVICE_START", "SERVICE_STOP");

    public AuditEvent classify(List<AuditRecord> records) {
        Objects.requireNonNull(records, "records");
        if (records.isEmpty()) {
            throw new IllegalArgumentException("Cannot classify an empty record group");
        }
        EventKey key = Objects.requireNonNull(records.getFirst(), "record").getKey();
        if (records.stream().anyMatch(record -> !record.getKey().equals(key))) {
            throw new IllegalArgumentException("All records in a group must have one event key");
        }

        boolean execution = records.stream().anyMatch(record -> record.getRecordType().equals("EXECVE"));
        boolean authentication = records.stream().anyMatch(record -> AUTH_TYPES.contains(record.getRecordType()));
        boolean system = records.stream().anyMatch(record -> SYSTEM_TYPES.contains(record.getRecordType()));
        boolean fileSystem = records.stream().anyMatch(record -> record.getRecordType().equals("PATH"));
        EventOutcome outcome = outcomeOf(records);

        if (execution) {
            return new ExecutionEvent(key, records, outcome, first(records, "exe", "comm"),
                first(records, "proctitle", "cmdline"), first(records, "uid"), first(records, "auid"));
        }
        if (authentication) {
            return new AuthenticationEvent(key, records, outcome, first(records, "acct"),
                first(records, "terminal", "tty"), first(records, "addr"));
        }
        if (system) {
            return new SystemEvent(key, records, outcome,
                records.stream().map(AuditRecord::getRecordType).filter(SYSTEM_TYPES::contains)
                    .findFirst().orElse(null), first(records, "unit"));
        }
        if (fileSystem) {
            List<String> paths = records.stream()
                .filter(record -> record.getRecordType().equals("PATH"))
                .map(record -> record.getField("name"))
                .filter(Objects::nonNull).toList();
            return new FileSystemEvent(key, records, outcome, paths, first(records, "operation"));
        }
        return new GenericAuditEvent(key, records, outcome);
    }

    private static String first(List<AuditRecord> records, String... names) {
        for (AuditRecord record : records) {
            for (String name : names) {
                String value = record.getField(name);
                if (value != null && !value.isBlank()) return value;
            }
        }
        return null;
    }

    private static EventOutcome outcomeOf(List<AuditRecord> records) {
        var outcomes = new ArrayList<EventOutcome>();
        for (AuditRecord record : records) {
            String type = record.getRecordType();
            String result = null;
            if (type.equals("SYSCALL")) result = record.getField("success");
            else if (AUTH_TYPES.contains(type) || SYSTEM_TYPES.contains(type)) result = record.getField("res");
            if (result == null) continue;
            switch (result.toLowerCase(Locale.ROOT)) {
                case "yes", "success", "succeeded" -> outcomes.add(EventOutcome.SUCCESS);
                case "no", "failed", "failure" -> outcomes.add(EventOutcome.FAILURE);
                default -> { }
            }
        }
        if (outcomes.isEmpty()) return EventOutcome.UNKNOWN;
        EventOutcome first = outcomes.getFirst();
        return outcomes.stream().allMatch(outcome -> outcome == first) ? first : EventOutcome.UNKNOWN;
    }
}
