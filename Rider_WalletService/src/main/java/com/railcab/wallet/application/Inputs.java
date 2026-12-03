package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import com.railcab.wallet.domain.model.Money;

import java.math.BigDecimal;
import java.util.UUID;

/** Parses textual inputs, answering VALIDATION_ERROR for malformed values. */
public final class Inputs {

    private Inputs() {
    }

    /** @return the UUID, or null for a null/blank value */
    public static UUID optionalUuid(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            throw invalid(field + " is not a valid id");
        }
    }

    /** @return the UUID; missing or malformed is a VALIDATION_ERROR */
    public static UUID uuid(String value, String field) {
        UUID id = optionalUuid(value, field);
        if (id == null) {
            throw invalid(field + " is required");
        }
        return id;
    }

    /** @return the UUID; a malformed value means the object can not exist (NOT_FOUND) */
    public static UUID pathId(String value, String what) {
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new WalletDomainException(WalletErrorCode.NOT_FOUND, what + " not found");
        }
    }

    /** @return the enum constant, or null for a null/blank value */
    public static <E extends Enum<E>> E optionalEnum(Class<E> type, String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw invalid(field + " has an unknown value");
        }
    }

    /** @return the enum constant; missing or unknown is a VALIDATION_ERROR */
    public static <E extends Enum<E>> E requiredEnum(Class<E> type, String value, String field) {
        E e = optionalEnum(type, value, field);
        if (e == null) {
            throw invalid(field + " is required");
        }
        return e;
    }

    /** @return the positive amount */
    public static Money positiveAmount(String value) {
        return Money.positive(value);
    }

    /**
     * @return the positive amount; missing is "Amount is required", more than two decimals or not above zero a
     *         VALIDATION_ERROR (the same answers as the decimal-string form)
     */
    public static Money positiveAmount(BigDecimal value) {
        if (value == null) {
            throw invalid("Amount is required");
        }
        Money money = Money.of(value);
        money.requirePositive();
        return money;
    }

    /** @return the amount (zero allowed); missing is "{field} is required", more than two decimals a VALIDATION_ERROR */
    public static Money amount(BigDecimal value, String field) {
        if (value == null) {
            throw invalid(field + " is required");
        }
        return Money.of(value);
    }

    /** @return the amount, or null when none was given; more than two decimals is a VALIDATION_ERROR */
    public static Money optionalAmount(BigDecimal value) {
        return value == null ? null : Money.of(value);
    }

    /** @return the trimmed, non-blank text */
    public static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw invalid(field + " is required");
        }
        return value.trim();
    }

    /** @return a VALIDATION_ERROR */
    public static WalletDomainException invalid(String message) {
        return new WalletDomainException(WalletErrorCode.VALIDATION_ERROR, message);
    }
}
