package com.matrimonial.api.util;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Reads amounts from JSON trees and loosely typed request maps in both shapes: the stage 3 object {@code {code, value}} and the
 * legacy bare number / numeric text (in the given default currency). Used by the request deserializer, by the {@code Map} bodies
 * of the ride actions and by the clients that read other services' answers.
 */
public final class MoneyJson {

    private MoneyJson() {
    }

    /**
     * An amount from a JSON value.
     *
     * @param node            the value: an object {code, value}, a number, numeric text, or null/missing
     * @param defaultCurrency the currency of a legacy number and of an object without a code
     * @param strict          true for requests: an amount with more decimals than its currency allows is rejected rather than
     *                        rounded
     * @return the amount, or null when the value is null, missing or an object without a value
     * @throws IllegalArgumentException when the value is not a number, the code is not ISO 4217, or (strict) has too many decimals
     */
    public static Money read(JsonNode node, String defaultCurrency, boolean strict) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (node.isObject()) {
            JsonNode code = node.path("code");
            String currency = code.isTextual() && !code.asText().isBlank() ? code.asText() : defaultCurrency;
            BigDecimal value = number(node.path("value"));
            return build(value, currency, strict);
        }
        BigDecimal value = number(node);
        if (value == null) {
            throw new IllegalArgumentException("Not an amount: " + node);
        }
        return build(value, defaultCurrency, strict);
    }

    /** An amount from a field of a JSON object (another service's answer): lenient, so a value is rounded, never rejected. */
    public static Money read(JsonNode parent, String field, String defaultCurrency) {
        try {
            return parent == null ? null : read(parent.path(field), defaultCurrency, false);
        } catch (IllegalArgumentException unreadable) {
            return null;
        }
    }

    /** The value of an amount field of a JSON object in either shape, or null (for arithmetic on other services' answers). */
    public static BigDecimal value(JsonNode parent, String field) {
        if (parent == null) {
            return null;
        }
        JsonNode node = parent.path(field);
        return number(node.isObject() ? node.path("value") : node);
    }

    /**
     * An amount from a loosely typed request body value: a {@code Map} {code, value}, a number or numeric text.
     *
     * @throws IllegalArgumentException when the value is present but not an amount
     */
    public static Money fromBody(Object value, String defaultCurrency) {
        if (value == null) {
            return null;
        }
        if (value instanceof Money money) {
            return money;
        }
        if (value instanceof Map<?, ?> map) {
            Object code = map.get("code");
            String currency = code instanceof String text && !text.isBlank() ? text : defaultCurrency;
            BigDecimal amount = decimal(map.get("value"));
            if (map.get("value") != null && amount == null) {
                throw new IllegalArgumentException("Not an amount: " + map.get("value"));
            }
            return build(amount, currency, true);
        }
        BigDecimal amount = decimal(value);
        if (amount == null) {
            throw new IllegalArgumentException("Not an amount: " + value);
        }
        return build(amount, defaultCurrency, true);
    }

    private static Money build(BigDecimal value, String currency, boolean strict) {
        if (value == null) {
            return null;
        }
        Money money = Money.of(value, currency);
        if (strict && !Money.fitsScale(value, money.code())) {
            throw new IllegalArgumentException("Too many decimals for " + money.code() + ": " + value.toPlainString());
        }
        return money;
    }

    private static BigDecimal number(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (node.isNumber()) {
            return node.decimalValue();
        }
        if (node.isTextual()) {
            return decimal(node.asText());
        }
        return null;
    }

    /** A number or numeric text as a decimal (through its text, so 10.1 stays 10.1); null when it is neither. */
    private static BigDecimal decimal(Object value) {
        if (value instanceof BigDecimal amount) {
            return amount;
        }
        if (value instanceof Number || value instanceof String) {
            String text = value.toString().trim();
            if (text.isEmpty()) {
                return null;
            }
            try {
                return new BigDecimal(text);
            } catch (NumberFormatException notADecimal) {
                return null;
            }
        }
        return null;
    }
}
