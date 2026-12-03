package com.rider.admin.shared.money;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;

/**
 * Reads a per-unit rate (per km, per minute) from JSON. A rate is not an amount, so the API carries it as a plain number, as
 * Rider_PricingService does; a client that still sends it as {@code { code, value }} has its value taken. Empty or unreadable
 * input reads as null.
 */
public final class RateJson {

    private RateJson() {
    }

    public static BigDecimal read(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        JsonNode number = node.isObject() ? node.get(MoneyConstants.VALUE_FIELD) : node;
        if (number == null || number.isNull()) {
            return null;
        }
        if (number.isNumber()) {
            return number.decimalValue();
        }
        String text = number.asText("").trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
