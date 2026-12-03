package com.realboom.qa.core;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One request of a Test Case Studio case (see docs/QA_DASHBOARD_DESIGN.md section 8), checked again here before anything is sent, so a
 * case that reached the runner through a bug or a hand-edited feature file still cannot call another host, steal a token or leak a secret.
 *
 * @param method  GET, POST, PUT, PATCH or DELETE
 * @param path    starts with /api/, no host, no query, no ..
 * @param query   query parameters
 * @param headers extra headers (never Authorization, Cookie, Host, X-Forwarded-*, Content-Length)
 * @param body    a JSON text, or {@code null}
 */
public record StudioRequest(String method, String path, Map<String, String> query, Map<String, String> headers, String body) {
    public static final int MAX_PATH = 300;
    public static final int MAX_QUERY = 20;
    public static final int MAX_HEADERS = 10;
    public static final int MAX_BODY_BYTES = 16 * 1024;

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE");
    private static final Set<String> BODY_METHODS = Set.of("POST", "PUT", "PATCH");
    private static final Set<String> FORBIDDEN_HEADERS = Set.of("authorization", "cookie", "host", "content-length", "proxy-authorization");
    private static final Pattern PATH = Pattern.compile("^/api/[A-Za-z0-9._~!$&'()*+,;=:@/{}%-]*$");
    private static final Pattern HEADER_NAME = Pattern.compile("^[A-Za-z0-9-]{1,60}$");
    /** A value that looks like a credential: a bearer token, a JWT, or a password-like field. */
    private static final Pattern SECRET = Pattern.compile(
            "(?i)bearer\\s+\\S+|eyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}\\.|\"(?:password|passwd|secret|otp|pin|token|access_?token|refresh_?token|api_?key)\"\\s*:");

    /** Reads a request from its JSON form; does not validate (call {@link #validate()}). */
    public static StudioRequest parse(String json) {
        try {
            JsonNode node = JSON.readTree(json);
            if (node == null || !node.isObject()) {
                throw new IllegalArgumentException("the studio request must be a JSON object");
            }
            JsonNode body = node.get("body");
            return new StudioRequest(text(node, "method").toUpperCase(Locale.ROOT), text(node, "path"), map(node.get("query")),
                    map(node.get("headers")), body == null || body.isNull() ? null : body.asText());
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("the studio request is not valid JSON");
        }
    }

    /** @throws IllegalArgumentException with the reason, when the request must not be sent */
    public StudioRequest validate() {
        require(METHODS.contains(method), "method must be one of " + METHODS);
        require(path != null && path.length() <= MAX_PATH && PATH.matcher(path).matches() && !path.contains(".."),
                "path must start with /api/, have no host, query or .., and be at most " + MAX_PATH + " characters");
        require(query.size() <= MAX_QUERY, "at most " + MAX_QUERY + " query parameters");
        require(headers.size() <= MAX_HEADERS, "at most " + MAX_HEADERS + " headers");
        headers.forEach((name, value) -> {
            require(HEADER_NAME.matcher(name).matches(), "bad header name " + name);
            String lower = name.toLowerCase(Locale.ROOT);
            require(!FORBIDDEN_HEADERS.contains(lower) && !lower.startsWith("x-forwarded-"), "header " + name + " is not allowed (sign-in is by the auth profile)");
            require(!SECRET.matcher(value).find(), "header " + name + " looks like a secret");
        });
        query.forEach((name, value) -> require(!SECRET.matcher(value).find(), "query parameter " + name + " looks like a secret"));
        if (body != null) {
            require(BODY_METHODS.contains(method), "a " + method + " request has no body");
            require(body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= MAX_BODY_BYTES, "body is larger than " + MAX_BODY_BYTES + " bytes");
            require(!SECRET.matcher(body).find(), "the body looks like it holds a secret");
            try {
                JSON.readTree(body);
            } catch (JsonProcessingException e) {
                throw new IllegalArgumentException("the body is not valid JSON");
            }
        }
        return this;
    }

    private static void require(boolean ok, String reason) {
        if (!ok) {
            throw new IllegalArgumentException(reason);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asText();
    }

    private static Map<String, String> map(JsonNode node) {
        Map<String, String> result = new LinkedHashMap<>();
        if (node != null && node.isObject()) {
            node.fields().forEachRemaining(e -> result.put(e.getKey(), e.getValue().asText()));
        }
        return result;
    }
}
