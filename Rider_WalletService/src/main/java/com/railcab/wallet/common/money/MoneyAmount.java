package com.railcab.wallet.common.money;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Locale;

/**
 * An amount on the wire: {@code { "code": "INR", "value": 150.00 }} (money stage 3). {@code code} is an ISO 4217 code and
 * {@code value} a JSON number. This is the platform's {@code Money} wire record; in this service it is named
 * {@code MoneyAmount} because {@code domain.model.Money} (the ledger's exact credit amount) already owns that name. The JSON
 * shape is identical to the other services'.
 *
 * <p>Reading also accepts the legacy forms (a bare number or a decimal string, read in the ledger currency), see
 * {@link MoneyAmountJsonDeserializer} (Jackson 3, web requests) and {@link MoneyAmountJackson2Deserializer} (Jackson 2).
 *
 * @param code  ISO 4217 code, upper case
 * @param value the amount
 */
@Schema(description = "An amount with its currency", example = "{\"code\": \"INR\", \"value\": 150.00}")
@tools.jackson.databind.annotation.JsonDeserialize(using = MoneyAmountJsonDeserializer.class)
@com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = MoneyAmountJackson2Deserializer.class)
public record MoneyAmount(
        @Schema(description = "ISO 4217 currency code", example = "INR") String code,
        @Schema(description = "Amount, a number rounded to the currency's decimals", example = "150.00") BigDecimal value) {

    /**
     * @return the amount in {@code code} (normalised to upper case), rounded HALF_UP to the currency's decimals
     * @throws IllegalArgumentException when the value is null or the code is not an ISO 4217 currency
     */
    public static MoneyAmount of(BigDecimal value, String code) {
        if (value == null) {
            throw new IllegalArgumentException("An amount needs a value");
        }
        String normalised = normalise(code);
        return new MoneyAmount(normalised, value.setScale(decimals(normalised), RoundingMode.HALF_UP));
    }

    /** @return the amount, or null when the value is null (a missing amount stays null on the wire) */
    public static MoneyAmount ofNullable(BigDecimal value, String code) {
        return value == null ? null : of(value, code);
    }

    /** @return the code upper-cased and trimmed; IllegalArgumentException when it is not an ISO 4217 currency */
    public static String normalise(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("A currency code is required");
        }
        String upper = code.trim().toUpperCase(Locale.ROOT);
        try {
            Currency.getInstance(upper);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Not an ISO 4217 currency code: " + code, e);
        }
        return upper;
    }

    /** @return the decimals the currency uses (INR 2, JPY 0, KWD 3); 2 for codes without a fixed number */
    public static int decimals(String code) {
        int digits = Currency.getInstance(code).getDefaultFractionDigits();
        return digits < 0 ? MoneyConstants.FALLBACK_DECIMALS : digits;
    }
}
