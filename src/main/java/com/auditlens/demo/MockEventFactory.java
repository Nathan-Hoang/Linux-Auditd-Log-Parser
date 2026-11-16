package com.auditlens.demo;

import com.auditlens.model.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class MockEventFactory {
    private MockEventFactory() { }

    public static List<AuditEvent> createEvents() {
        var executionKey = key(1, 15);
        var authenticationKey = key(2, 30);
        var fileSystemKey = key(3, 45);
        var systemKey = key(4, 60);
        var genericKey = key(5, 75);

        return List.of(
            new ExecutionEvent(executionKey, List.of(record("EXECVE", executionKey, 1,
                Map.of("exe", "/usr/bin/id", "uid", "1000"))), EventOutcome.SUCCESS,
                "/usr/bin/id", "id -u", "1000", "1000"),
            new AuthenticationEvent(authenticationKey, List.of(record("USER_AUTH", authenticationKey, 2,
                Map.of("acct", "demo", "res", "failed"))), EventOutcome.FAILURE,
                "demo", "tty1", "192.0.2.10"),
            new FileSystemEvent(fileSystemKey, List.of(record("PATH", fileSystemKey, 3,
                Map.of("name", "/var/tmp/auditlens-demo"))), EventOutcome.UNKNOWN,
                List.of("/var/tmp/auditlens-demo"), null),
            new SystemEvent(systemKey, List.of(record("SERVICE_START", systemKey, 4,
                Map.of("unit", "demo.service"))), EventOutcome.SUCCESS,
                "SERVICE_START", "demo.service"),
            new GenericAuditEvent(genericKey, List.of(record("CONFIG_CHANGE", genericKey, 5,
                Map.of("op", "demo configuration event"))), EventOutcome.UNKNOWN)
        );
    }

    private static EventKey key(long serial, long second) {
        return new EventKey("demo-host", Instant.parse("2026-01-01T00:00:00Z").plusSeconds(second), serial);
    }

    private static AuditRecord record(String type, EventKey key, int line, Map<String, String> fields) {
        return new AuditRecord(type, key, fields, "type=" + type + " msg=audit(demo:" + key.serial() + ")", line);
    }
}
