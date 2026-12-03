package com.realboom.qa.core;

import io.restassured.path.json.JsonPath;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Where a detail page gets a real id from (see docs/QA_DASHBOARD_DESIGN.md section 9): a read-only list call and the JSON path of the id
 * of its first record, written in the screen catalog as {@code GET /api/v1/uam/users?page=0&size=1 | $.responseObject.content[0].id}.
 * Everything here is pure (no network); the call itself is made by the steps.
 *
 * @param path     the gateway path with its query, always under /api/
 * @param jsonPath the JSON path of the id in the answer, starting with {@code $}
 */
public record IdSource(String path, String jsonPath) {
    /** The placeholder of the id in a catalog path. */
    public static final String PLACEHOLDER = "{id}";

    private static final Pattern FORMAT = Pattern.compile("^GET (/api/[A-Za-z0-9._~!$&'()*+;=:@/?%-]{1,280}) \\| (\\$[A-Za-z0-9_.\\[\\]-]{0,150})$");
    /** A plain id: letters, digits and . _ : - only, so it can never change the address it is put into. */
    private static final Pattern PLAIN_ID = Pattern.compile("^[A-Za-z0-9._:-]{1,100}$");

    /** @throws IllegalArgumentException when the text is not a read-only call under /api/ with a JSON path */
    public static IdSource parse(String text) {
        Matcher m = FORMAT.matcher(text == null ? "" : text.trim());
        if (!m.matches() || m.group(1).contains("..") || m.group(2).equals("$")) {
            throw new IllegalArgumentException("the id source must be \"GET /api/... | $.json.path\"");
        }
        return new IdSource(m.group(1), m.group(2));
    }

    /**
     * The id of the first record in the answer, or empty when the list has none.
     *
     * @throws IllegalArgumentException when the answer holds something that is not a plain id (the answer itself is never quoted)
     */
    public Optional<String> extract(String body) {
        Object value;
        try {
            value = JsonPath.from(body == null ? "" : body).get(restAssuredPath());
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("the answer of the id source is not JSON or does not have the expected shape");
        }
        if (value instanceof List<?> list) {
            value = list.isEmpty() ? null : list.get(0);
        }
        if (value == null || String.valueOf(value).isBlank()) {
            return Optional.empty();
        }
        String id = String.valueOf(value);
        if (!PLAIN_ID.matcher(id).matches()) {
            throw new IllegalArgumentException("the id found is not a plain id (letters, digits and . _ : - up to 100)");
        }
        return Optional.of(id);
    }

    /** The catalog path with the placeholder replaced by the id. */
    public static String substitute(String pathTemplate, String id) {
        if (!pathTemplate.contains(PLACEHOLDER) || !PLAIN_ID.matcher(id).matches()) {
            throw new IllegalArgumentException("not a detail path or not a plain id");
        }
        return pathTemplate.replace(PLACEHOLDER, id);
    }

    /** {@code $.a.b[0].c} becomes {@code a.b[0].c}; {@code $[0].c} becomes {@code [0].c} (what REST Assured reads). */
    String restAssuredPath() {
        String rest = jsonPath.substring(1);
        return rest.startsWith(".") ? rest.substring(1) : rest;
    }
}
