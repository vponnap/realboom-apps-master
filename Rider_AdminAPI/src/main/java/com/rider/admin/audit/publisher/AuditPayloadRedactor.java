package com.rider.admin.audit.publisher;

import static com.rider.admin.audit.publisher.AuditPublishConstants.*;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Pure redaction of before/after snapshots before they leave the service: secrets masked, phone/email masked, size capped. */
public final class AuditPayloadRedactor {

    private AuditPayloadRedactor() {
    }

    /** @return a redacted deep copy (never null); null input gives an empty map */
    public static Map<String, Object> redact(Map<String, Object> source) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (source != null) {
            copy(source, out, 0);
        }
        return out;
    }

    private static void copy(Map<?, ?> from, Map<String, Object> to, int depth) {
        for (Map.Entry<?, ?> e : from.entrySet()) {
            String key = String.valueOf(e.getKey());
            to.put(key, SECRET_KEY.matcher(key).matches() ? MASK : value(e.getValue(), depth + 1));
        }
    }

    private static Object value(Object v, int depth) {
        if (v == null || v instanceof Number || v instanceof Boolean) return v;
        if (depth > MAX_DEPTH) return MASK;
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> nested = new LinkedHashMap<>();
            copy(m, nested, depth);
            return nested;
        }
        if (v instanceof Collection<?> c) {
            return c.stream().limit(MAX_LIST_ITEMS).map(x -> value(x, depth + 1)).toList();
        }
        return text(String.valueOf(v));
    }

    private static String text(String s) {
        String masked = PHONE.matcher(EMAIL.matcher(s).replaceAll(MASK)).replaceAll(MASK);
        return masked.length() > MAX_STRING_LENGTH ? masked.substring(0, MAX_STRING_LENGTH) : masked;
    }

    /** UPPER_SNAKE of at most {@code max} chars, or null when nothing usable remains. */
    public static String upperSnake(String s, int max) {
        if (s == null || s.isBlank()) return null;
        String v = s.trim().replaceAll("[^A-Za-z0-9]+", "_").toUpperCase(Locale.ROOT).replaceAll("^_+|_+$", "");
        if (v.isEmpty()) return null;
        return v.length() > max ? v.substring(0, max) : v;
    }
}
