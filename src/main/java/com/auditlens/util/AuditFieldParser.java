package com.auditlens.util;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Extracts a documented subset of raw Auditd fields. First duplicate wins;
 * top-level values precede the one-level quoted msg envelope. Raw evidence is
 * retained by AuditRecord, including unrecognized tokens and repeated keys.
 */
public final class AuditFieldParser {
    private static final Pattern KEY = Pattern.compile("[A-Za-z_][A-Za-z0-9_\\[\\]]*");

    public Map<String, String> parse(String body) {
        var fields = scan(body);
        String message = fields.get("msg");
        if (message != null) scan(message).forEach(fields::putIfAbsent);
        return Collections.unmodifiableMap(fields);
    }

    private LinkedHashMap<String, String> scan(String text) {
        var fields = new LinkedHashMap<String, String>();
        int cursor = 0;
        while (cursor < text.length()) {
            while (cursor < text.length() && Character.isWhitespace(text.charAt(cursor))) cursor++;
            if (cursor == text.length()) break;
            int start = cursor;
            while (cursor < text.length() && !Character.isWhitespace(text.charAt(cursor))
                    && text.charAt(cursor) != '=') cursor++;
            String key = text.substring(start, cursor);
            if (cursor == text.length() || text.charAt(cursor) != '=' || !KEY.matcher(key).matches()) {
                // An unsupported free-text token is still preserved verbatim in rawLine.
                while (cursor < text.length() && !Character.isWhitespace(text.charAt(cursor))) cursor++;
                continue;
            }
            cursor++;
            if (cursor == text.length() || Character.isWhitespace(text.charAt(cursor))) {
                throw new IllegalArgumentException("Missing value for field '" + key + "'");
            }
            char quote = text.charAt(cursor);
            String value;
            if (quote == '\'' || quote == '"') {
                cursor++;
                var decoded = new StringBuilder();
                boolean closed = false;
                while (cursor < text.length()) {
                    char current = text.charAt(cursor++);
                    if (current == quote) { closed = true; break; }
                    if (current == '\\' && cursor < text.length()) {
                        char next = text.charAt(cursor);
                        if (next == quote || next == '\\') { decoded.append(next); cursor++; continue; }
                    }
                    decoded.append(current);
                }
                if (!closed) throw new IllegalArgumentException("Unterminated quoted value for field '" + key + "'");
                if (cursor < text.length() && !Character.isWhitespace(text.charAt(cursor))) {
                    throw new IllegalArgumentException("Expected whitespace after quoted field '" + key + "'");
                }
                value = decoded.toString();
            } else {
                start = cursor;
                while (cursor < text.length() && !Character.isWhitespace(text.charAt(cursor))) cursor++;
                value = text.substring(start, cursor);
            }
            fields.putIfAbsent(key, value);
        }
        return fields;
    }
}
