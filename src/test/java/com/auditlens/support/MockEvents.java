package com.auditlens.support;

import com.auditlens.model.AuditEvent;
import com.auditlens.model.AuditRecord;
import com.auditlens.model.EventKey;
import com.auditlens.service.EventClassifier;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Small in-memory events for Search/Statistics unit tests, built with the team's
 * EventClassifier so subtypes, users, details and outcomes are realistic.
 * Order of {@link #all()}: execution, authentication, file system, system, other, conflict.
 */
public final class MockEvents {
    private MockEvents() { }
    private static final EventClassifier CLASSIFIER = new EventClassifier();

    private static EventKey key(String node, long second, long serial) {
        return new EventKey(node, Instant.ofEpochSecond(1_792_483_200L + second, 125_000_000), serial);
    }
    private static AuditRecord rec(EventKey key, String type, int line, String raw, Map<String, String> fields) {
        return new AuditRecord(type, key, fields, raw, line);
    }

    /** EXECUTION · FAILURE · uid 1000 · cat /etc/shadow. */
    public static AuditEvent failedShadowRead() {
        var k = key("web-01", 0, 501);
        return CLASSIFIER.classify(List.of(
            rec(k, "SYSCALL", 1, "node=web-01 type=SYSCALL msg=audit(…:501): success=no uid=1000 exe=\"/usr/bin/cat\"",
                Map.of("success", "no", "uid", "1000", "auid", "1000", "exe", "/usr/bin/cat")),
            rec(k, "EXECVE", 2, "node=web-01 type=EXECVE msg=audit(…:501): argc=2 a0=\"cat\" a1=\"/etc/shadow\"",
                Map.of("argc", "2", "a0", "cat", "a1", "/etc/shadow"))));
    }

    /** AUTHENTICATION · SUCCESS · acct Alice from 10.1.2.3. */
    public static AuditEvent aliceLogin() {
        var k = key("web-01", 10, 502);
        return CLASSIFIER.classify(List.of(
            rec(k, "USER_LOGIN", 3, "node=web-01 type=USER_LOGIN msg=audit(…:502): msg='op=login acct=\"Alice\" addr=10.1.2.3 res=success'",
                Map.of("uid", "0", "op", "login", "acct", "Alice", "exe", "/usr/sbin/sshd",
                    "addr", "10.1.2.3", "terminal", "ssh", "res", "success"))));
    }

    /** FILE_SYSTEM · SUCCESS · two PATH records. */
    public static AuditEvent tmpCleanup() {
        var k = key("db-02", 20, 503);
        return CLASSIFIER.classify(List.of(
            rec(k, "SYSCALL", 4, "node=db-02 type=SYSCALL msg=audit(…:503): success=yes uid=0 exe=\"/usr/bin/rm\"",
                Map.of("success", "yes", "uid", "0", "exe", "/usr/bin/rm")),
            rec(k, "PATH", 5, "node=db-02 type=PATH msg=audit(…:503): item=0 name=\"/var/tmp/cache.db\"",
                Map.of("item", "0", "name", "/var/tmp/cache.db")),
            rec(k, "PATH", 6, "node=db-02 type=PATH msg=audit(…:503): item=1 name=\"/var/tmp\"",
                Map.of("item", "1", "name", "/var/tmp"))));
    }

    /** SYSTEM · FAILURE · nginx failed to start. */
    public static AuditEvent nginxStartFailed() {
        var k = key("web-01", 30, 504);
        return CLASSIFIER.classify(List.of(
            rec(k, "SERVICE_START", 7, "node=web-01 type=SERVICE_START msg=audit(…:504): unit=nginx res=failed",
                Map.of("unit", "nginx", "res", "failed"))));
    }

    /** OTHER · UNKNOWN · unfamiliar record type. */
    public static AuditEvent unfamiliarRecord() {
        var k = key("", 40, 505);
        return CLASSIFIER.classify(List.of(
            rec(k, "FUTURE_RECORD", 8, "type=FUTURE_RECORD msg=audit(…:505): note=\"QuantumWidget\"",
                Map.of("note", "QuantumWidget"))));
    }

    /** AUTHENTICATION · UNKNOWN (conflicting explicit results) · acct bob. */
    public static AuditEvent conflictingAuth() {
        var k = key("web-01", 50, 506);
        return CLASSIFIER.classify(List.of(
            rec(k, "USER_AUTH", 9, "node=web-01 type=USER_AUTH msg=audit(…:506): msg='acct=\"bob\" res=success'",
                Map.of("acct", "bob", "res", "success")),
            rec(k, "USER_LOGIN", 10, "node=web-01 type=USER_LOGIN msg=audit(…:506): msg='acct=\"bob\" res=failed'",
                Map.of("acct", "bob", "res", "failed"))));
    }

    public static List<AuditEvent> all() {
        return List.of(failedShadowRead(), aliceLogin(), tmpCleanup(), nginxStartFailed(),
            unfamiliarRecord(), conflictingAuth());
    }
}
