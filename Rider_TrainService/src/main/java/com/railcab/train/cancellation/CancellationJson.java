package com.railcab.train.cancellation;

import com.railcab.train.common.money.Amounts;
import com.railcab.train.common.money.Money;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.railcab.train.booking.persistence.TrainBooking;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Small helpers for reading the IRCTC JSON stored on a booking and in IRCTC responses, which are
 * inherently dynamic. All methods are null-safe and never throw on malformed input.
 */
public final class CancellationJson {

    private static final ObjectMapper PARSER = new ObjectMapper();
    private static final Pattern LEADING_NUMBER = Pattern.compile("^\\s*[+-]?\\d*\\.?\\d+");

    private CancellationJson() {
    }

    /** Parses stored JSON text; returns an empty object for null, blank or malformed text. */
    public static JsonNode parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return JsonNodeFactory.instance.objectNode();
        }
        try {
            JsonNode node = PARSER.readTree(raw);
            return node == null ? JsonNodeFactory.instance.objectNode() : node;
        } catch (Exception e) {
            return JsonNodeFactory.instance.objectNode();
        }
    }

    /** Text of a field, or null when absent or JSON null. */
    public static String text(JsonNode obj, String field) {
        if (obj == null) {
            return null;
        }
        JsonNode v = obj.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }

    /** Text of a field, or the empty string. */
    public static String textOrEmpty(JsonNode obj, String field) {
        String v = text(obj, field);
        return v == null ? "" : v;
    }

    /** First non-blank value, or the last value when all are blank. */
    public static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return values.length > 0 ? values[values.length - 1] : null;
    }

    /** Name of the passenger array in a booking response, or null when it has none. */
    public static String passengerKey(JsonNode br) {
        if (br == null) {
            return null;
        }
        if (br.has("psgnDtlList")) {
            return "psgnDtlList";
        }
        return br.has("passengerList") ? "passengerList" : null;
    }

    /** The passenger array, or null when the booking response has none. */
    public static JsonNode passengers(JsonNode br) {
        String key = passengerKey(br);
        return key != null && br.get(key).isArray() ? br.get(key) : null;
    }

    /** IRCTC reservation id: from the stored response, else the booking columns. */
    public static String resolveReservationId(TrainBooking booking, JsonNode br) {
        String v = text(br, "txnId");
        if (v == null) {
            v = text(br, "reservationId");
        }
        if (v == null) {
            v = text(br, "reservationID");
        }
        if (v == null) {
            v = booking.getReservationId();
        }
        if (v == null) {
            v = booking.getTransactionId();
        }
        return v;
    }

    /** Numeric value of a field (a leading number is parsed out of text, like parseFloat); zero if none. */
    public static BigDecimal num(JsonNode obj, String field) {
        if (obj == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal v = toBigDecimal(obj.get(field));
        return v == null ? BigDecimal.ZERO : v;
    }

    /** Converts a JSON node to a decimal, or null when absent or not numeric. */
    public static BigDecimal toBigDecimal(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        try {
            if (node.isNumber()) {
                return node.decimalValue();
            }
            Matcher m = LEADING_NUMBER.matcher(node.asText(""));
            return m.find() ? new BigDecimal(m.group().trim()) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Elements of an array node; a bare object becomes a one-element list; anything else is empty. */
    public static List<JsonNode> arrayOrSingleton(JsonNode raw) {
        if (raw == null || raw.isNull() || raw.isMissingNode()) {
            return List.of();
        }
        if (raw.isArray()) {
            List<JsonNode> list = new ArrayList<>(raw.size());
            raw.forEach(list::add);
            return list;
        }
        return raw.isObject() ? List.of(raw) : List.of();
    }

    /** First element of an array, or the object itself, or an empty object. */
    public static JsonNode firstOrObject(JsonNode raw) {
        List<JsonNode> list = arrayOrSingleton(raw);
        return list.isEmpty() ? JsonNodeFactory.instance.objectNode() : list.get(0);
    }

    /**
     * Converts an IRCTC JSON node to plain Java values (maps, lists, strings, numbers) for a response
     * payload, so serialisation does not depend on which Jackson generation the web layer uses.
     * Returns null for null or JSON null.
     */
    public static Object plain(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        return PARSER.convertValue(node, Object.class);
    }

    /**
     * An IRCTC amount for a response, as {@code {code, value}} in the deployment's currency (IRCTC amounts are rupees);
     * null when the node carries no number.
     */
    public static Money amount(JsonNode node) {
        return Amounts.of(toBigDecimal(node));
    }

    /** Never-null view of a node for putting into a response. */
    public static JsonNode nullSafe(JsonNode node) {
        return node == null ? JsonNodeFactory.instance.nullNode() : node;
    }

    /** URL path-segment encoding. */
    public static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
