package com.rider.admin.shared.money;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Reading and rounding amounts as {@link BigDecimal} (never a double, which loses paise). Values come from Mongo documents
 * (a double, an int, a Decimal128, or the decimal text Spring Data writes for a BigDecimal), from JSON answers of other
 * services and from request bodies; each is read through its decimal text so 10.1 stays 10.1.
 */
public final class Amounts {

    private Amounts() {
    }

    /**
     * A stored, answered or requested value as an amount.
     *
     * @param value a {@link BigDecimal}, any {@link Number} (Decimal128 included) or a numeric text
     * @return the amount, or null when the value is missing, not a number or not finite
     */
    public static BigDecimal of(Object value) {
        if (value instanceof BigDecimal amount) {
            return amount;
        }
        if (value instanceof Money money) {
            return money.value();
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

    /** The first of {@code values} that reads as an amount ({@link #of(Object)}), or null when none does. */
    public static BigDecimal firstOf(Object... values) {
        for (Object value : values) {
            BigDecimal amount = of(value);
            if (amount != null) {
                return amount;
            }
        }
        return null;
    }

    /**
     * A JSON field as an amount, or null when the field is missing or not a number. Reads both shapes other services send: the
     * stage 3 object {@code {code, value}} (its value) and the legacy bare number or numeric text.
     */
    public static BigDecimal of(JsonNode node, String field) {
        return MoneyJson.value(node, field);
    }

    /** The amount, or zero when it is missing. */
    public static BigDecimal orZero(BigDecimal amount) {
        return amount == null ? BigDecimal.ZERO : amount;
    }

    /** The sum of the amounts; nulls are skipped. */
    public static BigDecimal sum(Stream<BigDecimal> amounts) {
        return amounts.filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** A computed amount to {@value MoneyConstants#AMOUNT_SCALE} decimals, half up; null stays null. */
    public static BigDecimal money(BigDecimal amount) {
        return amount == null ? null : amount.setScale(MoneyConstants.AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    /** A total in whole currency units, rounded half up; a missing total is zero. */
    public static BigDecimal whole(BigDecimal amount) {
        return orZero(amount).setScale(MoneyConstants.WHOLE_UNITS_SCALE, RoundingMode.HALF_UP);
    }

    /** A dashboard total in whole currency units ({@link #whole(BigDecimal)}) as {@code {code, value}} in the deployment currency. */
    public static Money wholeMoney(BigDecimal amount) {
        return Money.of(whole(amount), MoneyDefaults.currency());
    }

    /** An amount as {@code {code, value}} in {@code code} (the deployment currency when null); null stays null. */
    public static Money money(BigDecimal amount, String code) {
        return Money.ofNullable(amount, code == null ? MoneyDefaults.currency() : code);
    }

    /**
     * {@code amount / count} to {@value MoneyConstants#AMOUNT_SCALE} decimals, half up; zero when {@code count} is not
     * positive.
     */
    public static BigDecimal average(BigDecimal amount, long count) {
        if (count <= 0) {
            return BigDecimal.ZERO.setScale(MoneyConstants.AMOUNT_SCALE);
        }
        return orZero(amount).divide(BigDecimal.valueOf(count), MoneyConstants.AMOUNT_SCALE, RoundingMode.HALF_UP);
    }
}
