package com.realboom.qa.core;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Remembers which API endpoints one scenario called (method, path, how many times, which status codes), so the QA portal can show
 * which documented endpoints the tests really reach. Only the path is kept, never the query, headers or body, and every id in the
 * path becomes {@code {id}}, so no personal data or per-record path ends up in the report.
 */
public final class EndpointLog {
    /** The type the scenario attachment carries; the publish script reads it from the Cucumber JSON. */
    public static final String MIME_TYPE = "application/vnd.realboom.endpoints+json";
    /** Most different endpoints kept for one scenario. */
    public static final int MAX_ENDPOINTS = 100;

    private static final Pattern ID_SEGMENT = Pattern.compile(
            "^(?:[0-9]+|[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}|[0-9a-fA-F]{16,})$");
    private static final ThreadLocal<Map<String, Entry>> CALLS = ThreadLocal.withInitial(LinkedHashMap::new);

    private EndpointLog() {
    }

    private static final class Entry {
        private final String method;
        private final String path;
        private int count;
        private final Set<Integer> statuses = new LinkedHashSet<>();

        private Entry(String method, String path) {
            this.method = method;
            this.path = path;
        }
    }

    /** Forgets everything recorded on this thread (call before each scenario). */
    public static void clear() {
        CALLS.get().clear();
    }

    /** Records one call. A call with no usable path is ignored. */
    public static void record(String method, String uri, int status) {
        String path = normalize(uri);
        if (method == null || path == null) {
            return;
        }
        String key = method.toUpperCase() + " " + path;
        Map<String, Entry> calls = CALLS.get();
        Entry entry = calls.get(key);
        if (entry == null) {
            if (calls.size() >= MAX_ENDPOINTS) {
                return;
            }
            entry = new Entry(method.toUpperCase(), path);
            calls.put(key, entry);
        }
        entry.count++;
        entry.statuses.add(status);
    }

    /** The path of an address without host or query, with every id segment replaced by {@code {id}}; {@code null} when there is none. */
    public static String normalize(String uri) {
        if (uri == null || uri.isBlank()) {
            return null;
        }
        String path;
        try {
            path = URI.create(uri.trim()).getPath();
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (path == null || path.isEmpty()) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        for (String segment : path.split("/")) {
            if (!segment.isEmpty()) {
                parts.add(ID_SEGMENT.matcher(segment).matches() ? "{id}" : segment);
            }
        }
        return parts.isEmpty() ? null : "/" + String.join("/", parts);
    }

    /** The recorded calls as a JSON array, or {@code null} when there were none. */
    public static String toJson() {
        Map<String, Entry> calls = CALLS.get();
        if (calls.isEmpty()) {
            return null;
        }
        StringBuilder json = new StringBuilder("[");
        boolean first = true;
        for (Entry e : calls.values()) {
            if (!first) {
                json.append(',');
            }
            first = false;
            json.append("{\"method\":\"").append(escape(e.method)).append("\",\"path\":\"").append(escape(e.path))
                    .append("\",\"count\":").append(e.count).append(",\"status\":[");
            json.append(String.join(",", e.statuses.stream().map(String::valueOf).toList())).append("]}");
        }
        return json.append(']').toString();
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
