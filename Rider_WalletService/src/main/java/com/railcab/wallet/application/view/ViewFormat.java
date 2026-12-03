package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.LedgerCurrency;
import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.domain.model.Money;

import java.math.BigDecimal;
import java.time.Instant;

/** Wire formats of the views: amounts as {@code {code, value}} in the ledger currency, instants as ISO-8601 UTC strings. */
public final class ViewFormat {

    private ViewFormat() {
    }

    /** @return the amount in the ledger currency, or null */
    public static MoneyAmount amount(Money money) {
        return money == null ? null : LedgerCurrency.amount(money.value());
    }

    /** @return a raw amount in the ledger currency, or zero when null (as the totals always answered) */
    public static MoneyAmount amount(BigDecimal value) {
        return LedgerCurrency.amount(value == null ? BigDecimal.ZERO : value);
    }

    /** @return the plain decimal text of an amount ({@code "10000.00"}), for exports and messages; null for null */
    public static String text(MoneyAmount amount) {
        return amount == null ? null : amount.value().toPlainString();
    }

    /** @return ISO-8601 instant, or null */
    public static String time(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    /** @return the id as string, or null */
    public static String id(Object id) {
        return id == null ? null : id.toString();
    }
}
