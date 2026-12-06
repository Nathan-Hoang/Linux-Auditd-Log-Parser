package com.auditlens.detection;

import com.auditlens.integration.IntegratedAnalysisGateway;
import com.auditlens.model.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.auditlens.detection.Rules.*;

class DetectionTest {
    @TempDir Path temp;
    private final YamlRuleLoader loader = new YamlRuleLoader();
    private final RuleCompiler compiler = new RuleCompiler();
    private final DetectionService engine = new DetectionService();
    private Path yaml(String body) throws Exception {
        var p = temp.resolve("rules.yaml"); Files.writeString(p, body); return p;
    }
    private String single(String condition) {
        return "version: 1\nrules:\n  - id: test\n    name: Test\n    severity: medium\n    match:\n      all:\n        - " + condition + "\n";
    }
    private AuditEvent auth(long serial, long seconds, String host, String account) {
        var key = new EventKey(host, Instant.EPOCH.plusSeconds(seconds), serial);
        var r = new AuditRecord("USER_AUTH", key, Map.of(), "raw-" + serial, 1);
        return new AuthenticationEvent(key, List.of(r), EventOutcome.FAILURE, account, "", "");
    }
    private RuleCompiler.CompiledRuleSet threshold(int count, int window, int cooldown) throws Exception {
        return compiler.compile(loader.load(yaml(single("{field: outcome, operator: equals, value: failure}")
            + "    aggregate:\n      group_by: [host, account]\n      window_seconds: " + window
            + "\n      threshold: " + count + "\n      cooldown_seconds: " + cooldown + "\n")));
    }
    @Test void shippedExampleUsesRealPipelineAndExactEvidence() throws Exception {
        var session = new IntegratedAnalysisGateway().load(Path.of("samples/detection-demo.log"), ignored -> {});
        var rules = compiler.compile(loader.load(Path.of("samples/detection-rules.yaml")));
        var report = engine.analyze(session.domainEvents(), rules);
        assertEquals(10, session.validRecords()); assertEquals(8, session.events().size()); assertTrue(session.issues().isEmpty());
        assertEquals(2, report.findings().size()); assertFalse(report.outputLimited());
        var threshold = report.findings().getFirst();
        assertEquals("repeated-auth-failures", threshold.ruleId()); assertEquals(5, threshold.matchedEventCount());
        assertEquals(List.of(0, 1, 2, 3, 4), threshold.evidence().stream().map(Finding.EventReference::sessionIndex).toList());
        assertEquals("execution-from-temp", report.findings().getLast().ruleId());
        assertEquals(6, report.findings().getLast().evidence().getFirst().sessionIndex());
        assertEquals(report, engine.analyze(session.domainEvents(), rules));
        assertThrows(UnsupportedOperationException.class, () -> report.findings().clear());
    }
    @Test void presentationFixtureHas501EventsAndAllSeverityLevels() throws Exception {
        var session = new IntegratedAnalysisGateway().load(Path.of("samples/detection-demo-501.log"), ignored -> {});
        var definitions = new ArrayList<>(loader.load(Path.of("samples/detection-rules.yaml")).rules());
        definitions.addAll(loader.load(Path.of("samples/presentation-identity-rule.yaml")).rules());
        var rules = compiler.compile(new RuleSet("presentation", "test", definitions));
        var report = engine.analyze(session.domainEvents(), rules);
        assertEquals(501, session.events().size()); assertEquals(1005, session.validRecords()); assertTrue(session.issues().isEmpty());
        assertEquals(Map.of(EventType.AUTHENTICATION, 201L, EventType.EXECUTION, 151L, EventType.FILE_SYSTEM, 101L,
                EventType.SYSTEM, 31L, EventType.OTHER, 17L), session.domainEvents().stream()
            .collect(java.util.stream.Collectors.groupingBy(AuditEvent::getEventType, java.util.stream.Collectors.counting())));
        assertEquals(37, report.findings().size()); assertFalse(report.outputLimited());
        assertEquals(Map.of(Severity.HIGH, 9L, Severity.MEDIUM, 17L, Severity.LOW, 11L), report.findings().stream()
            .collect(java.util.stream.Collectors.groupingBy(Finding::severity, java.util.stream.Collectors.counting())));
    }
    @Test void inclusiveWindowAndCooldownBoundaries() throws Exception {
        var rules = threshold(2, 60, 60);
        var events = List.of(auth(1,0,"h","a"), auth(2,60,"h","a"), auth(3,61,"h","a"), auth(4,120,"h","a"));
        var report = engine.analyze(events, rules);
        assertEquals(List.of(Instant.EPOCH.plusSeconds(60), Instant.EPOCH.plusSeconds(120)),
            report.findings().stream().map(Finding::lastObserved).toList());
        assertEquals(3, report.findings().getLast().matchedEventCount());
        assertTrue(engine.analyze(List.of(auth(1,0,"h","a"), auth(2,61,"h","a")), rules).findings().isEmpty());
    }
    @Test void separatesGroupsExcludesMissingAndSortsWithoutChangingDataset() throws Exception {
        var rules = threshold(2,60,60);
        var events = List.of(auth(4,20,"h1","a"), auth(3,10,"h2","a"), auth(2,10,"h1","b"),
            auth(1,0,"h1","a"), auth(5,20,"","a"), auth(6,20,"h1",""));
        var original = List.copyOf(events);
        var report = engine.analyze(events, rules);
        assertEquals(1, report.findings().size()); assertEquals(List.of(3,0), report.findings().getFirst().evidence().stream().map(Finding.EventReference::sessionIndex).toList());
        assertEquals(2, report.excludedEvents().get("test")); assertEquals(original, events);
    }
    @Test void exactTimestampAndRepeatedOccurrenceReferencesRemainDistinct() throws Exception {
        var event = auth(1,0,"h","a");
        var report = engine.analyze(List.of(event,event,event), threshold(2,60,60));
        assertEquals(1, report.findings().size());
        assertEquals(List.of(0,1), report.findings().getFirst().evidence().stream().map(Finding.EventReference::sessionIndex).toList());
    }
    @ParameterizedTest @ValueSource(strings = {
        "{field: executable, operator: contains, value: '/tmp/'}",
        "{field: executable, operator: starts_with, value: '/tmp/'}",
        "{field: executable, operator: equals, value: '/tmp/helper'}",
        "{field: executable, operator: in, value: ['/bin/other', '/tmp/helper']}",
        "{field: executable, operator: exists, value: true}",
        "{field: account, operator: exists, value: false}"
    }) void literalOperators(String condition) throws Exception {
        var session = new IntegratedAnalysisGateway().load(Path.of("samples/detection-demo.log"), ignored -> {});
        var event = session.domainEvents().get(6);
        assertEquals(1, engine.analyze(List.of(event), compiler.compile(loader.load(yaml(single(condition))))).findings().size());
    }
    @Test void multiValuePathsAnyUnknownAndCaseSemantics() throws Exception {
        var key = new EventKey("h", Instant.EPOCH, 1);
        var r = new AuditRecord("PATH", key, Map.of(), "raw", 1);
        var event = new FileSystemEvent(List.of(r), EventOutcome.UNKNOWN, "", "", Map.of(), List.of("/etc/a", "/tmp/b"));
        var rules = compiler.compile(loader.load(yaml(single("{field: path, operator: equals, value: '/tmp/b'}"))));
        assertEquals(1, engine.analyze(List.of(event), rules).findings().size());
        rules = compiler.compile(loader.load(yaml(single("{field: path, operator: contains, value: '/ETC/'}"))));
        assertTrue(engine.analyze(List.of(event), rules).findings().isEmpty());
        rules = compiler.compile(loader.load(yaml(single("{field: account, operator: equals, value: 'alice'}")
            .replace("all:", "any:") + "        - {field: outcome, operator: equals, value: UNKNOWN}\n")));
        assertEquals(1, engine.analyze(List.of(event), rules).findings().size());
    }
    @ParameterizedTest @ValueSource(strings = {
        "{field: typo, operator: equals, value: x}", "{field: uid, operator: regex, value: x}",
        "{field: uid, operator: equals, value: 1000}", "{field: outcome, operator: equals, value: maybe}",
        "{field: category, operator: contains, value: execution}", "{field: account, operator: exists, value: 'false'}",
        "{field: uid, operator: in, value: []}", "{field: uid, operator: equals, value: x, typo: true}"
    }) void rejectsInvalidConditions(String condition) throws Exception {
        assertThrows(java.io.IOException.class, () -> loader.load(yaml(single(condition))));
    }
    @Test void rejectsSchemaDuplicatesTagsAliasesAndLimits() throws Exception {
        var base = single("{field: uid, operator: equals, value: '1000'}");
        for (String body : List.of(base.replace("version: 1", "version: 2"), base.replace("version: 1", "version: 1\nversion: 1"),
                base.replace("severity: medium", "severity: medium\n    strange: true"),
                base.replace("value: '1000'", "value: !!java/object '1000'"),
                base.replace("value: '1000'", "value: &a '1000'") + "        - {field: uid, operator: equals, value: *a}\n",
                base + "---\nversion: 1\nrules: []\n", "x: " + "[".repeat(20) + "0" + "]".repeat(20))) {
            assertThrows(java.io.IOException.class, () -> loader.load(yaml(body)), body);
        }
        assertThrows(java.io.IOException.class, () -> loader.load(yaml(base + base.substring(base.indexOf("  - id:")))));
        assertThrows(java.io.IOException.class, () -> loader.load(yaml("x".repeat(YamlRuleLoader.MAX_BYTES + 1))));
    }
    @Test void disabledRulesStillValidateAndDoNotEvaluate() throws Exception {
        var rules = compiler.compile(loader.load(yaml(single("{field: outcome, operator: equals, value: failure}")
            .replace("severity: medium", "severity: medium\n    enabled: false"))));
        assertEquals(0, rules.rules().size()); assertTrue(engine.analyze(List.of(auth(1,0,"h","a")), rules).findings().isEmpty());
    }
    @Test void rejectsInvalidAggregation() throws Exception {
        for (String aggregate : List.of("group_by: [host, host]\n      window_seconds: 60\n      threshold: 2\n      cooldown_seconds: 60",
                "group_by: [pid]\n      window_seconds: 60\n      threshold: 2\n      cooldown_seconds: 60",
                "group_by: [host]\n      window_seconds: 0\n      threshold: 2\n      cooldown_seconds: 60"))
            assertThrows(java.io.IOException.class, () -> loader.load(yaml(single("{field: outcome, operator: equals, value: failure}")
                + "    aggregate:\n      " + aggregate)));
    }
    @Test void findingAndEvidenceLimitsAreExplicit() throws Exception {
        var event = auth(1,0,"h","a");
        var repeated = Collections.nCopies(DetectionService.MAX_FINDINGS + 1, event);
        var rules = compiler.compile(loader.load(yaml(single("{field: outcome, operator: equals, value: failure}"))));
        var report = engine.analyze(repeated, rules);
        assertEquals(DetectionService.MAX_FINDINGS, report.findings().size()); assertTrue(report.outputLimited());
        report = engine.analyze(Collections.nCopies(201, event), threshold(201,60,60));
        assertEquals(201, report.findings().getFirst().matchedEventCount());
        assertEquals(200, report.findings().getFirst().evidence().size()); assertTrue(report.findings().getFirst().evidenceTruncated());
    }
    @Test void cancellationDoesNotLeakStateToNextRun() throws Exception {
        var rules = threshold(2,60,60);
        try { Thread.currentThread().interrupt(); assertThrows(java.util.concurrent.CancellationException.class,
            () -> engine.analyze(List.of(auth(1,0,"h","a")), rules)); }
        finally { Thread.interrupted(); }
        assertTrue(engine.analyze(List.of(auth(1,0,"h","a")), rules).findings().isEmpty());
    }
    @Test void largeExistingFixtureRunsWithoutChangingEvents() throws Exception {
        var session = new IntegratedAnalysisGateway().load(Path.of("samples/demo-audit-large.log"), ignored -> {});
        var rules = compiler.compile(loader.load(Path.of("samples/detection-rules.yaml")));
        long start = System.nanoTime(); var report = engine.analyze(session.domainEvents(), rules);
        assertFalse(report.outputLimited()); assertEquals(8192, session.events().size());
        assertEquals(2, report.evaluatedRules());
        System.out.printf("Detection large fixture: %,d events in %.3f s%n", session.events().size(), (System.nanoTime()-start)/1e9);
    }
    @Test void hundredThousandLinesRetainCompleteResultsAtExactFindingLimit() throws Exception {
        var log = temp.resolve("100000-lines.log");
        try (var writer = Files.newBufferedWriter(log)) {
            for (int i = 0; i < 50_000; i++) {
                String exe = i % 10 == 0 ? "/tmp/helper" : "/usr/bin/id";
                String prefix = "node=host-" + (i % 3) + " type=";
                String identity = " msg=audit(" + (1792483200L + i) + ".000:" + i + "): ";
                writer.write(prefix + "SYSCALL" + identity + "success=yes uid=1000 pid=" + i + " exe=\"" + exe + "\"\n");
                writer.write(prefix + "EXECVE" + identity + "argc=1 a0=\"" + exe + "\"\n");
            }
        }
        var session = new IntegratedAnalysisGateway().load(log, ignored -> {});
        assertEquals(100_000, session.validRecords()); assertEquals(50_000, session.domainEvents().size());
        assertTrue(session.issues().isEmpty());
        var rules = compiler.compile(loader.load(Path.of("samples/detection-rules.yaml")));
        long start = System.nanoTime(); var report = engine.analyze(session.domainEvents(), rules);
        assertEquals(5000, report.findings().size()); assertFalse(report.outputLimited()); assertEquals(2, report.evaluatedRules());
        assertEquals(49_990, report.findings().getLast().evidence().getFirst().sessionIndex());
        System.out.printf("Detection 100,000-line synthetic fixture: 50,000 events / 5,000 findings in %.3f s%n", (System.nanoTime()-start)/1e9);
    }
}
