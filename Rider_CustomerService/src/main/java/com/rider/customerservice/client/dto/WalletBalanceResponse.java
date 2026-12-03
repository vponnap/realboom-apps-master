package com.rider.customerservice.client.dto;

import com.rider.customerservice.shared.money.Money;
import java.math.BigDecimal;

/**
 * The part of Rider_WalletService's {@code WalletSummary} ({@code GET /users/{userId}/balance}) that the
 * account-deletion guard reads: the spendable balance and the amount reserved by open holds. A missing field is
 * treated as zero (a user the wallet has never seen has no account). Both are {@code {code, value}}; a legacy bare number is
 * still read.
 */
public record WalletBalanceResponse(Money balance, Money held) {

    /** The money still in the wallet: spendable balance plus held amounts (a missing one counts as zero). */
    public BigDecimal total() {
        return amount(balance).add(amount(held));
    }

    private static BigDecimal amount(Money money) {
        return money == null ? BigDecimal.ZERO : money.value();
    }
}
