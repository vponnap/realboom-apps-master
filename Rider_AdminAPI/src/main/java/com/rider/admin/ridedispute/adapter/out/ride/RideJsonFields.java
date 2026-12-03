package com.rider.admin.ridedispute.adapter.out.ride;


import com.rider.admin.shared.money.MoneyJson;
import com.rider.admin.shared.money.MoneyDefaults;
import com.fasterxml.jackson.databind.JsonNode;
import com.rider.admin.shared.time.JsonTimestamps;
import com.rider.admin.shared.time.TolerantTimestamps;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;

/** Null-safe readers for fields of RideService's ride JSON. Pure functions. */
final class RideJsonFields {

    private RideJsonFields() {
    }

    /** Text of a field, or null when it is missing, null or blank. */
    static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isNull() || value.isMissingNode()) {
            return null;
        }
        String text = value.asText();
        return text.isBlank() ? null : text;
    }

    /** A number field as a double, or null when it is not a number. */
    static Double decimal(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isNumber() ? value.asDouble() : null;
    }

    /**
     * A money field kept exact, or null when it is not set: the value of a {code, value} object (money stage 3) or a legacy
     * number / numeric text.
     */
    static BigDecimal money(JsonNode node, String field) {
        return MoneyJson.value(node, field);
    }

    /** The ride's currency: the code of the first of {@code fields} that is a {code, value} object, else the deployment one. */
    static String currency(JsonNode node, String... fields) {
        for (String field : fields) {
            JsonNode code = node.path(field).path("code");
            if (code.isTextual() && !code.asText().isBlank()) {
                return code.asText();
            }
        }
        return MoneyDefaults.currency();
    }

    /** A timestamp in any shape RideService writes (zone-less values read in {@code sourceZone}), or null. */
    static Instant instant(JsonNode node, String field, ZoneId sourceZone) {
        return TolerantTimestamps.toInstant(JsonTimestamps.raw(node, field), sourceZone);
    }
}
