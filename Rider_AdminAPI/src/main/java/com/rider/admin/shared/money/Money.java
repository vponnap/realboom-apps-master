package com.rider.admin.shared.money;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Locale;

/**
 * An amount as it travels on the wire (money stage 3): {@code {"code": "INR", "value": 150.00}}. {@code code} is an ISO 4217
 * code in upper case; {@code value} is a JSON number rounded to the currency's decimal places (INR 2, JPY 0, KWD 3), half up.
 * A missing amount is a null {@code Money}, never a {@code Money} with a null value.
 *
 * <p>Requests may still send the legacy shape (a bare number or numeric text); {@link MoneyJsonDeserializer} reads it in the
 * deployment currency ({@code rider.admin.currency}). Responses always carry the object.
 *
 * @param code  ISO 4217 currency code, upper case
 * @param value the amount, at the currency's scale
 */
@JsonDeserialize(using = MoneyJsonDeserializer.class)
public record Money(String code, BigDecimal value) {

    /**
     * An amount in a currency, with the code normalised (trimmed, upper case) and the value rounded half up to the currency's
     * decimal places.
     *
     * @throws IllegalArgumentException when the code is not an ISO 4217 currency or the value is null
     */
    public static Money of(BigDecimal value, String code) {
        if (value == null) {
            throw new IllegalArgumentException("A money value is required");
        }
        Currency currency = currency(code);
        return new Money(currency.getCurrencyCode(), value.setScale(scaleOf(currency), RoundingMode.HALF_UP));
    }

    /** {@link #of(BigDecimal, String)}, or null when the value is null. */
    public static Money ofNullable(BigDecimal value, String code) {
        return value == null ? null : of(value, code);
    }

    /** The value of a possibly missing amount: null when the amount is null. */
    public static BigDecimal valueOf(Money money) {
        return money == null ? null : money.value();
    }

    /** The code of a possibly missing amount: null when the amount is null. */
    public static String codeOf(Money money) {
        return money == null ? null : money.code();
    }

    /** Decimal places of {@code code} (2 for a currency without a fixed number, such as XAU). */
    public static int scaleOf(String code) {
        return scaleOf(currency(code));
    }

    /** Whether {@code value} has no more decimals than {@code code} allows. */
    public static boolean fitsScale(BigDecimal value, String code) {
        return value.stripTrailingZeros().scale() <= scaleOf(code);
    }

    private static int scaleOf(Currency currency) {
        int digits = currency.getDefaultFractionDigits();
        return digits < 0 ? MoneyConstants.AMOUNT_SCALE : digits;
    }

    private static Currency currency(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("A currency code is required");
        }
        String normalised = code.trim().toUpperCase(Locale.ROOT);
        if (!normalised.matches(MoneyConstants.CURRENCY_CODE_PATTERN)) {
            throw new IllegalArgumentException("Not an ISO 4217 currency code: " + code);
        }
        try {
            return Currency.getInstance(normalised);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Not an ISO 4217 currency code: " + code, unknown);
        }
    }
}
