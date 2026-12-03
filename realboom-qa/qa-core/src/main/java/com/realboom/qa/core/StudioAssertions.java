package com.realboom.qa.core;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.restassured.path.json.JsonPath;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The checks of a Test Case Studio case. {@link #check} runs every assertion and returns ALL the ones that failed, so one run shows
 * the whole picture instead of the first problem.
 */
public final class StudioAssertions {
    public static final int MAX_ASSERTIONS = 20;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> TYPES = Set.of("STATUS", "JSON_PATH_EXISTS", "JSON_PATH_EQUALS", "JSON_PATH_CONTAINS", "HEADER_CONTAINS", "MAX_TIME_MS");

    private StudioAssertions() {
    }

    /**
     * @param assertionsJson a JSON array of assertions
     * @param status         the HTTP status of the response
     * @param body           the response body
     * @param headers        the response headers (names compared without case)
     * @param millis         how long the call took
     * @return a text for each failed assertion; empty when all passed
     * @throws IllegalArgumentException when the assertions themselves are malformed
     */
    public static List<String> check(String assertionsJson, int status, String body, Map<String, String> headers, long millis) {
        JsonNode list;
        try {
            list = JSON.readTree(assertionsJson);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("the assertions are not valid JSON");
        }
        if (list == null || !list.isArray() || list.isEmpty() || list.size() > MAX_ASSERTIONS) {
            throw new IllegalArgumentException("the assertions must be a list of 1 to " + MAX_ASSERTIONS);
        }
        boolean hasStatus = false;
        List<String> failures = new ArrayList<>();
        for (JsonNode a : list) {
            String type = a.path("type").asText("");
            if (!TYPES.contains(type)) {
                throw new IllegalArgumentException("unknown assertion type " + type);
            }
            hasStatus |= "STATUS".equals(type);
            String failure = one(type, a, status, body, headers, millis);
            if (failure != null) {
                failures.add(failure);
            }
        }
        if (!hasStatus) {
            throw new IllegalArgumentException("a studio case must say which status it expects (a STATUS assertion)");
        }
        return failures;
    }

    private static String one(String type, JsonNode a, int status, String body, Map<String, String> headers, long millis) {
        JsonNode expected = a.get("expected");
        String expectedText = expected == null || expected.isNull() ? "" : expected.asText();
        switch (type) {
            case "STATUS": {
                List<Integer> codes = new ArrayList<>();
                if (expected != null && expected.isArray()) {
                    expected.forEach(n -> codes.add(n.asInt()));
                } else if (expected != null && expected.isNumber()) {
                    codes.add(expected.asInt());
                }
                if (codes.isEmpty() || codes.size() > 5) {
                    throw new IllegalArgumentException("STATUS needs 1 to 5 expected codes");
                }
                return codes.contains(status) ? null : "expected HTTP status " + codes + " but was " + status;
            }
            case "MAX_TIME_MS": {
                long max = expected == null ? 0 : expected.asLong();
                if (max < 1 || max > 60000) {
                    throw new IllegalArgumentException("MAX_TIME_MS needs 1 to 60000");
                }
                return millis <= max ? null : "expected the call to take at most " + max + " ms but it took " + millis + " ms";
            }
            case "HEADER_CONTAINS": {
                String name = a.path("name").asText("");
                String value = headers.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(name)).map(Map.Entry::getValue).findFirst().orElse(null);
                if (value == null) {
                    return "expected header " + name + " but the response has none";
                }
                return value.toLowerCase(Locale.ROOT).contains(expectedText.toLowerCase(Locale.ROOT)) ? null
                        : "expected header " + name + " to contain \"" + expectedText + "\" but it was \"" + value + "\"";
            }
            default:
                return jsonPath(type, a.path("path").asText(""), expectedText, body);
        }
    }

    private static String jsonPath(String type, String path, String expected, String body) {
        if (!path.startsWith("$.") || path.length() > 200) {
            throw new IllegalArgumentException("a JSON path must start with $. and be at most 200 characters: " + path);
        }
        Object value;
        try {
            value = JsonPath.from(body == null ? "" : body).get(path.substring(2));
        } catch (RuntimeException e) {
            return "expected " + path + " but the response is not JSON";
        }
        switch (type) {
            case "JSON_PATH_EXISTS":
                return value != null ? null : "expected " + path + " to exist but it is missing";
            case "JSON_PATH_EQUALS":
                return value != null && String.valueOf(value).equals(expected) ? null
                        : "expected " + path + " to equal \"" + expected + "\" but it was " + (value == null ? "missing" : "\"" + value + "\"");
            default:
                return value != null && String.valueOf(value).contains(expected) ? null
                        : "expected " + path + " to contain \"" + expected + "\" but it was " + (value == null ? "missing" : "\"" + value + "\"");
        }
    }
}
