package com.auditlens.util;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.regex.Pattern;

/**
 * Extracts a documented subset of raw Auditd fields. First duplicate wins;
 * top-level values precede the one-level quoted msg envelope. Raw evidence is
 * retained by AuditRecord, including unrecognized tokens and repeated keys.
 */
public final class AuditFieldParser {
    private static final Pattern KEY = Pattern.compile("[A-Za-z_][A-Za-z0-9_\\[\\]]*");
    private static final Set<String> AUTH = Set.of("USER_AUTH", "USER_ACCT", "USER_LOGIN", "LOGIN");
    private static final Set<String> SYSTEM = Set.of("SYSTEM_BOOT", "SYSTEM_SHUTDOWN", "SERVICE_START", "SERVICE_STOP");

    /** Only unambiguous result fields from supported scopes reach the classifier. */
    public Map<String, String> parseRecord(String recordType, String body) {
        var duplicates = new HashSet<String>();
        var outer = scan(body, duplicates);
        var nestedDuplicates = new HashSet<String>();
        var nested = outer.containsKey("msg") ? scan(outer.get("msg"), nestedDuplicates)
            : new LinkedHashMap<String, String>();
        var result = new LinkedHashMap<>(outer);
        nested.forEach(result::putIfAbsent);
        result.remove("success");
        result.remove("res");
        if (recordType.equals("SYSCALL") && !duplicates.contains("success") && outer.containsKey("success"))
            result.put("success", outer.get("success"));
        if (SYSTEM.contains(recordType) && !duplicates.contains("res") && outer.containsKey("res"))
            result.put("res", outer.get("res"));
        if (AUTH.contains(recordType)) {
            boolean useNested = !duplicates.contains("msg");
            boolean ambiguous = duplicates.contains("res") || (useNested &&
                (nestedDuplicates.contains("res") || outer.containsKey("res") && nested.containsKey("res")));
            if (!ambiguous) {
                if (outer.containsKey("res")) result.put("res", outer.get("res"));
                else if (useNested && nested.containsKey("res")) result.put("res", nested.get("res"));
            }
        }
        return Collections.unmodifiableMap(result);
    }

    public Map<String, String> parse(String body) {
        var fields = scan(body);
        String message = fields.get("msg");
        if (message != null) scan(message).forEach(fields::putIfAbsent);
        return Collections.unmodifiableMap(fields);
    }

    private LinkedHashMap<String, String> scan(String text) {
        return scan(text, new HashSet<>());
    }

    private LinkedHashMap<String, String> scan(String text, Set<String> duplicates) {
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
            if (fields.putIfAbsent(key, value) != null) duplicates.add(key);
        }
        return fields;
    }
}
