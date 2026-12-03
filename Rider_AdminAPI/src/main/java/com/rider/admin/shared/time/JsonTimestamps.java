package com.rider.admin.shared.time;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/** Adapts a Jackson node to the plain values {@link TolerantTimestamps} understands. */
public final class JsonTimestamps {

    private JsonTimestamps() {
    }

    /** The raw value of a field (text, number or array of numbers), or null when absent, null or another shape. */
    public static Object raw(JsonNode node, String field) {
        return raw(node == null ? null : node.path(field));
    }

    /** The raw value of a node, or null when it is missing, null or an object. */
    public static Object raw(JsonNode value) {
        if (value == null || value.isNull() || value.isMissingNode()) {
            return null;
        }
        if (value.isArray()) {
            List<Object> parts = new ArrayList<>();
            value.forEach(part -> parts.add(part.isNumber() ? (Object) part.asLong() : part.asText()));
            return parts;
        }
        if (value.isNumber()) {
            return value.numberValue();
        }
        if (value.isTextual()) {
            return value.asText();
        }
        return null;
    }
}
