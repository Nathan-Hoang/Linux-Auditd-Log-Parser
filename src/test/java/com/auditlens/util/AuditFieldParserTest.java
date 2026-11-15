package com.auditlens.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class AuditFieldParserTest {
    private final AuditFieldParser parser = new AuditFieldParser();

    @Test void readsQuotedEmptyEscapedAndUnquotedValues() {
        var fields = parser.parse("""
            uid=1000 name="hello world" empty="" a0='one two' a1="say \\"hi\\"" cwd="C:\\tmp" a2="a\\\\b" a3="x=y"
            """);
        assertEquals("1000", fields.get("uid"));
        assertEquals("hello world", fields.get("name"));
        assertEquals("", fields.get("empty"));
        assertEquals("one two", fields.get("a0"));
        assertEquals("say \"hi\"", fields.get("a1"));
        assertEquals("C:\\tmp", fields.get("cwd"));
        assertEquals("a\\b", fields.get("a2"));
        assertEquals("x=y", fields.get("a3"));
    }

    @Test void nestedMessageRetainsEnvelopeAndTopLevelPrecedenceRegardlessOfOrder() {
        var fields = parser.parse("msg='op=PAM:authentication acct=\"alice smith\" uid=9 res=failed' uid=0 res=success");
        assertEquals("alice smith", fields.get("acct"));
        assertEquals("PAM:authentication", fields.get("op"));
        assertEquals("0", fields.get("uid"));
        assertEquals("success", fields.get("res"));
        assertEquals("op=PAM:authentication acct=\"alice smith\" uid=9 res=failed", fields.get("msg"));
    }

    @Test void firstDuplicateWinsAndUnsupportedTextAndHexAreNotInvented() {
        var fields = parser.parse("opaque-fragment name=first name=second a0[0]=68656C6C6F missing=(null)");
        assertEquals("first", fields.get("name"));
        assertEquals("68656C6C6F", fields.get("a0[0]"));
        assertEquals("(null)", fields.get("missing"));
        assertEquals(3, fields.size());
        assertThrows(UnsupportedOperationException.class, () -> fields.put("x", "y"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a=", "a= b=2", "a=\"open", "a='open", "a=\"ok\"junk", "msg='acct=\"open'"})
    void reportsMalformedFieldSyntax(String input) {
        assertThrows(IllegalArgumentException.class, () -> parser.parse(input));
    }
}
