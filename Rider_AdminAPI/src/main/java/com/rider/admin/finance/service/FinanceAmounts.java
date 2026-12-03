package com.rider.admin.finance.service;


import com.rider.admin.shared.money.Money;
import com.rider.admin.shared.money.Amounts;

import java.math.BigDecimal;
import java.util.stream.Stream;

/**
 * Money arithmetic of the finance overview: every amount is a {@link BigDecimal} (never a double, which loses paise), a missing
 * amount counts as zero, and the dashboard totals are whole rupees rounded half up (as the screen has always shown them).
 * Reading and rounding live in the shared {@link Amounts}; this keeps the finance overview's zero-for-missing rules.
 */
final class FinanceAmounts {

    private FinanceAmounts() {
    }

    /** The sum of the amounts; nulls are skipped. */
    static BigDecimal sum(Stream<BigDecimal> amounts) {
        return Amounts.sum(amounts);
    }

    /** The amount, or zero when it is missing. */
    static BigDecimal orZero(BigDecimal amount) {
        return Amounts.orZero(amount);
    }

    /**
     * A stored or answered value as an amount: a number as it is written (a double through its decimal text, a Decimal128, or
     * the decimal text Spring Data writes for a BigDecimal), anything else zero.
     */
    static BigDecimal of(Object value) {
        return Amounts.orZero(Amounts.of(value));
    }

    /** A total in whole rupees as {@code {code, value}} in the deployment currency (money stage 3). */
    static Money money(BigDecimal amount) {
        return Amounts.wholeMoney(amount);
    }

    /** A total in whole rupees, rounded half up. */
    static BigDecimal rupees(BigDecimal amount) {
        return Amounts.whole(amount);
    }
}
