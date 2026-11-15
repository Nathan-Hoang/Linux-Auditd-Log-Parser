package com.auditlens.integration;

import com.auditlens.api.EventCategory;
import com.auditlens.api.EventFilter;
import com.auditlens.api.EventOutcome;
import com.auditlens.parser.AuditdLogParser;
import com.auditlens.parser.LogParser;
import com.auditlens.service.EventAssembler;
import com.auditlens.service.EventClassifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ParserPipelineIntegrationTest {
    private final IntegratedAnalysisGateway gateway = new IntegratedAnalysisGateway();
    @TempDir Path temporary;

    @Test void repeatedAndUnsupportedNestedResultsRemainUnknownThroughTheRealPipeline() throws Exception {
        var input = temporary.resolve("outcome-scopes.audit");
        var lines = List.of(
            "type=USER_AUTH msg=audit(1792483200.125:9001): acct=alice res=success res=failed",
            "type=SYSCALL msg=audit(1792483201.125:9002): uid=1000 msg='success=yes'",
            "type=SYSCALL msg=audit(1792483202.125:9003): success=yes success=no",
            "type=USER_AUTH msg=audit(1792483203.125:9004): res=success msg='res=failed'",
            "type=USER_AUTH msg=audit(1792483204.125:9005): msg='res=success res=failed'",
            "type=USER_AUTH msg=audit(1792483205.125:9006): msg='res=success' msg='res=failed'",
            "type=SERVICE_START msg=audit(1792483206.125:9007): msg='res=success'",
            "type=USER_AUTH msg=audit(1792483207.125:9008): msg='op=PAM:authentication acct=alice res=failed'",
            "type=SYSCALL msg=audit(1792483208.125:9009): success=yes",
            "type=SERVICE_START msg=audit(1792483209.125:9010): res=success");
        Files.write(input, lines);
        var session = gateway.load(input, p -> { });
        assertEquals(10, session.validRecords());
        assertTrue(session.issues().isEmpty());
        assertEquals(List.of(EventOutcome.UNKNOWN, EventOutcome.UNKNOWN, EventOutcome.UNKNOWN,
            EventOutcome.UNKNOWN, EventOutcome.UNKNOWN, EventOutcome.UNKNOWN, EventOutcome.UNKNOWN,
            EventOutcome.FAILURE, EventOutcome.SUCCESS, EventOutcome.SUCCESS),
            session.events().stream().map(e -> e.outcome()).toList());
        assertEquals(lines, session.events().stream().map(e -> e.records().getFirst().rawLine()).toList());
        assertEquals(7, gateway.search(session, new EventFilter("", null, EventOutcome.UNKNOWN)).size());
        assertEquals(1, gateway.search(session, new EventFilter(" ALICE ", EventCategory.AUTHENTICATION, EventOutcome.FAILURE)).size());
        assertEquals(7, gateway.statistics(session).outcomes().get(EventOutcome.UNKNOWN));
    }

    @Test void productionGrammarAndDiagnosticsReachPresentationWithoutLosingPrecision() throws Exception {
        var input = temporary.resolve("production.audit");
        Files.writeString(input, """
            node=host-a type=EXECVE msg=audit(1:1): a0="say \\"hello\\""
            node=host-a type=PATH msg=audit(1:1): name="/tmp/a b"
            invalid line
            node=host-b type=9999 msg=audit(1.123456789:1): evidence=6869
            """);
        var session = gateway.load(input, p -> { });
        assertEquals(3, session.validRecords());
        assertEquals(2, session.events().size());
        assertEquals(3, session.issues().getFirst().lineNumber());
        assertEquals(123456789, session.events().getLast().key().timestamp().getNano());
        assertEquals(EventCategory.EXECUTION, session.events().getFirst().category());
        assertEquals("say \"hello\"", session.events().getFirst().fields().get("Command"));
        assertEquals(1, gateway.search(session, new EventFilter("a b", null, null)).size());
        assertEquals("9999", session.events().getLast().records().getFirst().type());
    }

    @Test void openAndDemoUseTheInjectedParserAndTemporaryDemoFileIsRemoved() throws Exception {
        var calls = new AtomicInteger();
        var lastPath = new AtomicReference<Path>();
        LogParser parser = path -> {
            calls.incrementAndGet(); lastPath.set(path);
            return new AuditdLogParser().parse(path);
        };
        var integrated = new IntegratedAnalysisGateway(parser, new EventAssembler(new EventClassifier()), new SessionQueries());
        var demo = integrated.demo(p -> { });
        assertEquals(1, calls.get());
        assertFalse(Files.exists(lastPath.get()));
        var opened = integrated.load(Path.of("samples/demo-audit.log"), p -> { });
        assertEquals(2, calls.get());
        assertEquals(demo.events(), opened.events());
        assertTrue(demo.demonstration()); assertFalse(opened.demonstration());
    }

    @Test void demoTemporaryFileIsAlsoRemovedWhenParsingFails() {
        var lastPath = new AtomicReference<Path>();
        LogParser parser = path -> { lastPath.set(path); throw new IOException("test read failure"); };
        var integrated = new IntegratedAnalysisGateway(parser, new EventAssembler(new EventClassifier()), new SessionQueries());
        assertThrows(IOException.class, () -> integrated.demo(p -> { }));
        assertFalse(Files.exists(lastPath.get()));
    }

    @Test void strictEncodingAndMissingFileAreFileFailuresRatherThanPartialSessions() throws Exception {
        var invalid = temporary.resolve("invalid-utf8.audit");
        Files.write(invalid, new byte[] { (byte) 0xC3, (byte) 0x28 });
        assertThrows(IOException.class, () -> gateway.load(invalid, p -> { }));
        assertThrows(IOException.class, () -> gateway.load(temporary.resolve("missing.audit"), p -> { }));
        assertEquals(0, gateway.statistics(null).totalEvents());
        assertTrue(gateway.search(null, new EventFilter("", null, null)).isEmpty());
    }
}
