package com.railcab.wallet.domain.model;

import com.railcab.wallet.domain.WalletDomainConstants;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * An amount of credits: a {@link BigDecimal} with scale 2. Arithmetic never loses precision; only explicit
 * derivations (percentages) round, with HALF_EVEN. Never use {@code double} for money.
 */
public final class Money implements Comparable<Money> {

    /** Zero credits. */
    public static final Money ZERO = new Money(BigDecimal.ZERO);

    private final BigDecimal value;

    private Money(BigDecimal value) {
        this.value = value.setScale(WalletDomainConstants.MONEY_SCALE, WalletDomainConstants.ROUNDING);
    }

    /**
     * @param value amount; more than two significant decimals is rejected (it would silently change the amount)
     * @return the money value
     */
    public static Money of(BigDecimal value) {
        Objects.requireNonNull(value, "value");
        if (value.stripTrailingZeros().scale() > WalletDomainConstants.MONEY_SCALE) {
            throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR, "Amounts have at most 2 decimals");
        }
        return new Money(value);
    }

    /**
     * @param value decimal string such as {@code "10000.00"}
     * @return the money value
     */
    public static Money of(String value) {
        if (value == null || value.isBlank()) {
            throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR, "Amount is required");
        }
        try {
            return of(new BigDecimal(value.trim()));
        } catch (NumberFormatException e) {
            throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR, "Amount is not a number");
        }
    }

    /**
     * Rounds a derived value (for example a percentage) to scale 2 with HALF_EVEN.
     *
     * @param value unrounded amount
     * @return the rounded money value
     */
    public static Money rounded(BigDecimal value) {
        return new Money(Objects.requireNonNull(value, "value"));
    }

    /**
     * @param value decimal string
     * @return the money value, which must be greater than zero
     */
    public static Money positive(String value) {
        Money money = of(value);
        money.requirePositive();
        return money;
    }

    /** @throws WalletDomainException VALIDATION_ERROR when this amount is not greater than zero */
    public void requirePositive() {
        if (!isPositive()) {
            throw new WalletDomainException(WalletErrorCode.VALIDATION_ERROR, "Amount must be greater than zero");
        }
    }

    /** @return the amount with scale 2 */
    public BigDecimal value() {
        return value;
    }

    /** @return this plus {@code other} */
    public Money plus(Money other) {
        return new Money(value.add(other.value));
    }

    /** @return this minus {@code other} */
    public Money minus(Money other) {
        return new Money(value.subtract(other.value));
    }

    /** @return the negated amount */
    public Money negate() {
        return new Money(value.negate());
    }

    /** @return the smaller of the two amounts */
    public Money min(Money other) {
        return compareTo(other) <= 0 ? this : other;
    }

    public boolean isPositive() {
        return value.signum() > 0;
    }

    public boolean isNegative() {
        return value.signum() < 0;
    }

    public boolean isZero() {
        return value.signum() == 0;
    }

    public boolean greaterThan(Money other) {
        return compareTo(other) > 0;
    }

    public boolean lessThan(Money other) {
        return compareTo(other) < 0;
    }

    @Override
    public int compareTo(Money other) {
        return value.compareTo(other.value);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Money other && value.compareTo(other.value) == 0;
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }

    /** @return the plain string with two decimals, e.g. {@code "10000.00"} (the JSON wire form) */
    @Override
    public String toString() {
        return value.toPlainString();
    }
}
