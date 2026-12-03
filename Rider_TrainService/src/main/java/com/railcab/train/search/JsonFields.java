package com.railcab.train.search;

import com.railcab.train.common.money.Money;
import com.railcab.train.common.money.Amounts;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Null-safe field readers for the dynamic IRCTC payloads (missing and JSON null both read as null).
 */
final class JsonFields {

    private JsonFields() {
    }

    static boolean present(JsonNode v) {
        return v != null && !v.isMissingNode() && !v.isNull();
    }

    static String text(JsonNode obj, String field) {
        if (obj == null) {
            return null;
        }
        JsonNode v = obj.path(field);
        return present(v) ? v.asText() : null;
    }

    static String textOrEmpty(JsonNode obj, String field) {
        String v = text(obj, field);
        return v == null ? "" : v;
    }

    static Double number(JsonNode obj, String field) {
        JsonNode v = obj == null ? null : obj.path(field);
        return present(v) ? v.asDouble() : null;
    }

    /**
     * An amount: exact, never through a double. A JSON number keeps its decimal digits; a numeric string is parsed; any
     * other value reads as zero (as {@link JsonNode#asDouble()} did before amounts were exact).
     */
    static BigDecimal amount(JsonNode obj, String field) {
        JsonNode v = obj == null ? null : obj.path(field);
        if (!present(v)) {
            return null;
        }
        if (v.isNumber()) {
            return v.decimalValue();
        }
        try {
            return new BigDecimal(v.asText().trim());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    /** An IRCTC amount as {@code {code, value}} in the deployment's currency (IRCTC amounts are rupees); null when absent. */
    static Money money(JsonNode obj, String field) {
        return Amounts.of(amount(obj, field));
    }

    static Integer integer(JsonNode obj, String field) {
        JsonNode v = obj == null ? null : obj.path(field);
        return present(v) ? v.asInt() : null;
    }

    /** Boolean only when the node is a real JSON boolean. */
    static Boolean bool(JsonNode obj, String field) {
        JsonNode v = obj == null ? null : obj.path(field);
        return present(v) && v.isBoolean() ? v.asBoolean() : null;
    }

    /** IRCTC sends some flags as the strings "true"/"false". */
    static Boolean boolFromText(JsonNode obj, String field) {
        JsonNode v = obj == null ? null : obj.path(field);
        return present(v) ? Boolean.valueOf("true".equalsIgnoreCase(v.asText())) : null;
    }
}
