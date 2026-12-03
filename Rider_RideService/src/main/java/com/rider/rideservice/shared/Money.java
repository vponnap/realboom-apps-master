package com.rider.rideservice.shared;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Locale;
import java.util.Objects;

/**
 * An amount of money on the wire: {@code { "code": "INR", "value": 150.00 }} (money stage 3). {@code code} is the ISO 4217
 * currency code, {@code value} a JSON number rounded to the currency's decimal places (INR 2, JPY 0, KWD 3). A missing amount
 * is {@code null}, never an object without a value. Domain and persistence keep {@link BigDecimal} plus the currency column
 * (V20); this type is used at the API, client and event edge. Reading also accepts the legacy bare number or numeric string
 * ({@link MoneyJsonDeserializer}); writing always produces the object.
 *
 * <p>The static helpers ({@link #scale}, {@link #currencyOf}, {@link #firstSet}) are the service's money helpers used by the
 * domain (amounts are exact {@link BigDecimal}s with two decimals, rounded HALF_UP, matching the NUMERIC(14,2) columns).
 */
@JsonDeserialize(using = MoneyJsonDeserializer.class)
@Schema(description = "An amount of money: ISO 4217 currency code and the amount rounded to the currency's decimal places.",
        example = "{\"code\": \"INR\", \"value\": 150.00}")
public record Money(
        @Schema(description = "ISO 4217 currency code, upper case", example = "INR") String code,
        @Schema(description = "The amount, a number rounded to the currency's decimal places", example = "150.00")
        BigDecimal value) {

    /** Decimal places stored and returned for every fare, fee and discount. */
    public static final int SCALE = 2;

    /** Currency an amount is recorded in when nothing else names one (fallback of {@code rider.ride.currency}). */
    public static final String DEFAULT_CURRENCY = "INR";

    /** Shape of a currency code (ISO 4217: three upper-case letters). */
    public static final String CURRENCY_CODE_REGEX = "[A-Z]{3}";

    /** Length of a stored currency code. */
    public static final int CURRENCY_CODE_LENGTH = 3;

    public Money {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(value, "value");
    }

    /**
     * The amount {@code value} in {@code code}: the code upper-cased and checked against ISO 4217, the value rounded HALF_UP to
     * the currency's decimal places.
     *
     * @throws IllegalArgumentException when the code is not an ISO 4217 currency
     */
    public static Money of(BigDecimal value, String code) {
        Objects.requireNonNull(value, "value");
        Currency currency = currency(code);
        return new Money(currency.getCurrencyCode(), value.setScale(fractionDigits(currency), RoundingMode.HALF_UP));
    }

    /** As {@link #of}, but a missing value gives no amount ({@code null}). */
    public static Money ofNullable(BigDecimal value, String code) {
        return value == null ? null : of(value, code);
    }

    /** The value of {@code money}, or {@code null} when there is no amount. */
    public static BigDecimal valueOf(Money money) {
        return money == null ? null : money.value();
    }

    /** The currency code of {@code money}, or {@code null} when there is no amount. */
    public static String codeOf(Money money) {
        return money == null ? null : money.code();
    }

    /**
     * The ISO 4217 currency for {@code code} (trimmed, upper-cased).
     *
     * @throws IllegalArgumentException when the code is blank or not an ISO 4217 currency
     */
    public static Currency currency(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Currency code is required");
        }
        try {
            return Currency.getInstance(code.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown currency code: " + code, e);
        }
    }

    /** Decimal places of {@code currency} (0 for currencies without minor units). */
    public static int fractionDigits(Currency currency) {
        return Math.max(currency.getDefaultFractionDigits(), 0);
    }

    /** True when {@code value} has no more decimal places than {@code currency} allows (trailing zeros ignored). */
    public static boolean fits(BigDecimal value, Currency currency) {
        return value.stripTrailingZeros().scale() <= fractionDigits(currency);
    }

    /** Rounds to {@link #SCALE} decimals, HALF_UP; {@code null} stays {@code null}. */
    public static BigDecimal scale(BigDecimal amount) {
        return amount == null ? null : amount.setScale(SCALE, RoundingMode.HALF_UP);
    }

    /** The currency of one amount: {@code currency} when the amount is set, otherwise none (as the V20 checks require). */
    public static String currencyOf(BigDecimal amount, String currency) {
        return amount == null ? null : currency;
    }

    /** {@code preferred} when it is set, otherwise {@code fallback}. */
    public static String firstSet(String preferred, String fallback) {
        return preferred != null ? preferred : fallback;
    }
}
