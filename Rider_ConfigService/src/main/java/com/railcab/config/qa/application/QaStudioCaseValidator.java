package com.railcab.config.qa.application;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaSecretScan;
import com.railcab.config.qa.domain.QaStudioAssertion;
import com.railcab.config.qa.domain.QaValidationException;

/**
 * Checks a studio case the way the Jenkins runner will check it again: the request must stay under {@code /api/} of the
 * gateway, carry no credentials, and the case must say which status it expects. Pure apart from reading the JSON body.
 * Throws {@link QaValidationException} with every problem found (at most 20).
 */
public final class QaStudioCaseValidator {

    private static final ObjectMapper JSON = new ObjectMapper().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private static final String SECRET_HINT = "looks like a secret; sign in with the auth profile instead";

    private QaStudioCaseValidator() {
    }

    /**
     * Validates a draft.
     *
     * @param d the draft, may be null
     * @throws QaValidationException when any rule is broken
     */
    public static void validate(QaStudioDraft d) {
        List<String> p = new ArrayList<>();
        if (d == null) {
            throw new QaValidationException(List.of("body: must be a JSON object"));
        }
        name(d, p);
        if (d.description() != null && d.description().strip().length() > QaConstants.MAX_STUDIO_DESCRIPTION) {
            add(p, "description: at most " + QaConstants.MAX_STUDIO_DESCRIPTION + " characters");
        }
        if (d.module() == null || !QaConstants.STUDIO_MODULE.matcher(d.module().strip()).matches()) {
            add(p, "module: an area tag such as uam or wallet (a-z 0-9 -, 2 to 40 characters)");
        }
        if (d.subModule() != null && d.subModule().strip().length() > QaConstants.MAX_STUDIO_SUB_MODULE) {
            add(p, "subModule: at most " + QaConstants.MAX_STUDIO_SUB_MODULE + " characters");
        }
        if (d.suite() == null || !QaConstants.STUDIO_SUITES.contains(d.suite())) {
            add(p, "suite: must be REGRESSION or SMOKE");
        }
        if (d.auth() == null || !QaConstants.STUDIO_AUTH.contains(d.auth())) {
            add(p, "auth: must be NONE, QA_ADMIN, CUSTOMER_A or CUSTOMER_B");
        }
        if (d.method() == null || !QaConstants.STUDIO_METHODS.contains(d.method())) {
            add(p, "method: must be GET, POST, PUT, PATCH or DELETE");
        }
        path(d.path(), p);
        pairs(d.query(), "query", QaConstants.MAX_STUDIO_QUERY, false, p);
        pairs(d.headers(), "headers", QaConstants.MAX_STUDIO_HEADERS, true, p);
        body(d, p);
        assertions(d.assertions(), p);
        if (!p.isEmpty()) {
            throw new QaValidationException(p);
        }
    }

    private static void name(QaStudioDraft d, List<String> p) {
        int length = d.name() == null ? 0 : d.name().strip().length();
        if (length < QaConstants.MIN_STUDIO_NAME || length > QaConstants.MAX_STUDIO_NAME) {
            add(p, "name: required, " + QaConstants.MIN_STUDIO_NAME + " to " + QaConstants.MAX_STUDIO_NAME + " characters");
        }
    }

    private static void path(String path, List<String> p) {
        if (path == null || path.isBlank()) {
            add(p, "path: required");
            return;
        }
        String lower = path.toLowerCase(Locale.ROOT);
        if (!path.startsWith(QaConstants.STUDIO_PATH_PREFIX)) {
            add(p, "path: must start with " + QaConstants.STUDIO_PATH_PREFIX);
        } else if (path.length() > QaConstants.MAX_STUDIO_PATH) {
            add(p, "path: at most " + QaConstants.MAX_STUDIO_PATH + " characters");
        } else if (path.contains("..") || lower.contains("%2e") || lower.contains("%2f") || lower.contains("%5c")) {
            add(p, "path: must not contain .. or an encoded dot or slash");
        } else if (path.contains("://") || path.contains("\\") || path.contains("@")) {
            add(p, "path: must be a path only, without a scheme, host or user");
        } else if (path.contains("?") || path.contains("#")) {
            add(p, "path: must not contain a query or fragment; use the query field");
        } else if (path.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))) {
            add(p, "path: must not contain spaces or control characters");
        }
    }

    private static void pairs(Map<String, String> pairs, String field, int max, boolean headers, List<String> p) {
        if (pairs == null || pairs.isEmpty()) {
            return;
        }
        if (pairs.size() > max) {
            add(p, field + ": at most " + max + " entries");
            return;
        }
        for (Map.Entry<String, String> e : pairs.entrySet()) {
            String name = e.getKey();
            String value = e.getValue();
            String at = field + "[" + (name == null ? "" : name) + "]";
            if (name == null || !(headers ? QaConstants.STUDIO_HEADER_NAME : QaConstants.STUDIO_NAME_PART).matcher(name).matches()) {
                add(p, field + ": the name \"" + (name == null ? "" : cut(name)) + "\" is not allowed");
                continue;
            }
            if (headers && forbiddenHeader(name)) {
                add(p, at + ": this header is set by the runner and cannot be used");
                continue;
            }
            if (value == null || value.length() > QaConstants.MAX_STUDIO_VALUE || value.chars().anyMatch(Character::isISOControl)) {
                add(p, at + ": a value of at most " + QaConstants.MAX_STUDIO_VALUE + " characters without control characters");
            } else if (QaSecretScan.looksLikeSecret(value) || (QaSecretScan.secretName(name) && !value.isBlank())) {
                add(p, at + ": " + SECRET_HINT);
            }
        }
    }

    private static boolean forbiddenHeader(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return QaConstants.STUDIO_FORBIDDEN_HEADERS.contains(lower) || lower.startsWith(QaConstants.STUDIO_FORBIDDEN_HEADER_PREFIX);
    }

    private static void body(QaStudioDraft d, List<String> p) {
        if (d.body() == null || d.body().isBlank()) {
            return;
        }
        if (d.method() == null || !QaConstants.STUDIO_BODY_METHODS.contains(d.method())) {
            add(p, "body: only POST, PUT and PATCH can have a body");
            return;
        }
        if (d.body().length() > QaConstants.MAX_STUDIO_BODY_BYTES
                || d.body().getBytes(StandardCharsets.UTF_8).length > QaConstants.MAX_STUDIO_BODY_BYTES) {
            add(p, "body: at most " + QaConstants.MAX_STUDIO_BODY_BYTES + " bytes");
            return;
        }
        JsonNode tree;
        try {
            tree = JSON.readTree(d.body());
        } catch (JsonProcessingException e) {
            add(p, "body: must be valid JSON");
            return;
        }
        if (tree == null || tree.isMissingNode()) {
            add(p, "body: must be valid JSON");
            return;
        }
        String found = secretIn(tree, "$");
        if (found != null) {
            add(p, "body: " + SECRET_HINT + " (at " + found + ")");
        }
    }

    /** The path of the first secret-looking field or value in the JSON, or null. */
    private static String secretIn(JsonNode node, String at) {
        if (node.isTextual() && QaSecretScan.looksLikeSecret(node.asText())) {
            return at;
        }
        if (node.isObject()) {
            var fields = node.fields();
            while (fields.hasNext()) {
                var field = fields.next();
                JsonNode value = field.getValue();
                boolean filled = value.isNumber() || value.isBoolean() || (value.isTextual() && !value.asText().isBlank())
                        || (value.isContainerNode() && value.size() > 0);
                if (QaSecretScan.secretName(field.getKey()) && filled) {
                    return at + "." + field.getKey();
                }
                String inner = secretIn(value, at + "." + field.getKey());
                if (inner != null) {
                    return inner;
                }
            }
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                String inner = secretIn(node.get(i), at + "[" + i + "]");
                if (inner != null) {
                    return inner;
                }
            }
        }
        return null;
    }

    private static void assertions(List<QaStudioAssertion> list, List<String> p) {
        if (list == null || list.isEmpty()) {
            add(p, "assertions: at least one (a STATUS check is required)");
            return;
        }
        if (list.size() > QaConstants.MAX_STUDIO_ASSERTIONS) {
            add(p, "assertions: at most " + QaConstants.MAX_STUDIO_ASSERTIONS);
            return;
        }
        boolean status = false;
        for (int i = 0; i < list.size(); i++) {
            QaStudioAssertion a = list.get(i);
            String at = "assertions[" + i + "]";
            if (a == null || a.type() == null || !QaConstants.STUDIO_ASSERTION_TYPES.contains(a.type())) {
                add(p, at + ".type: must be STATUS, JSON_PATH_EXISTS, JSON_PATH_EQUALS, JSON_PATH_CONTAINS, HEADER_CONTAINS or MAX_TIME_MS");
                continue;
            }
            status |= "STATUS".equals(a.type());
            assertion(a, at, p);
        }
        if (!status) {
            add(p, "assertions: a STATUS check is required (say which status the call must answer with)");
        }
    }

    private static void assertion(QaStudioAssertion a, String at, List<String> p) {
        switch (a.type()) {
            case "STATUS" -> statusCodes(a.expected(), at, p);
            case "MAX_TIME_MS" -> {
                if (!(a.expected() instanceof Number n) || n.doubleValue() != Math.floor(n.doubleValue()) || n.longValue() < 1
                        || n.longValue() > QaConstants.MAX_STUDIO_TIME_MS) {
                    add(p, at + ".expected: a whole number of milliseconds from 1 to " + QaConstants.MAX_STUDIO_TIME_MS);
                }
            }
            case "HEADER_CONTAINS" -> {
                if (a.name() == null || !QaConstants.STUDIO_HEADER_NAME.matcher(a.name()).matches()) {
                    add(p, at + ".name: the response header name (letters, digits and -)");
                }
                text(a.expected(), at, true, p);
            }
            case "JSON_PATH_EXISTS" -> jsonPath(a.path(), at, p);
            default -> {
                jsonPath(a.path(), at, p);
                text(a.expected(), at, true, p);
            }
        }
    }

    private static void statusCodes(Object expected, String at, List<String> p) {
        if (!(expected instanceof List<?> codes) || codes.isEmpty() || codes.size() > QaConstants.MAX_STUDIO_STATUS_CODES
                || codes.stream().anyMatch(c -> !(c instanceof Integer i) || i < 100 || i > 599)) {
            add(p, at + ".expected: 1 to " + QaConstants.MAX_STUDIO_STATUS_CODES + " status codes between 100 and 599");
        }
    }

    private static void jsonPath(String path, String at, List<String> p) {
        if (path == null || !path.startsWith("$") || path.length() > QaConstants.MAX_STUDIO_JSON_PATH
                || path.chars().anyMatch(Character::isISOControl)) {
            add(p, at + ".path: a JSON path starting with $ such as $.responseObject.id (at most "
                    + QaConstants.MAX_STUDIO_JSON_PATH + " characters)");
        }
    }

    private static void text(Object expected, String at, boolean required, List<String> p) {
        if (!(expected instanceof String s) || (required && s.isEmpty()) || s.length() > QaConstants.MAX_STUDIO_VALUE
                || s.chars().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\t')) {
            add(p, at + ".expected: text of 1 to " + QaConstants.MAX_STUDIO_VALUE + " characters");
        } else if (QaSecretScan.looksLikeSecret(s)) {
            add(p, at + ".expected: " + SECRET_HINT);
        }
    }

    private static String cut(String text) {
        return text.length() > 30 ? text.substring(0, 30) + "..." : text;
    }

    private static void add(List<String> problems, String problem) {
        if (problems.size() < QaConstants.MAX_ERRORS) {
            problems.add(problem);
        }
    }
}
