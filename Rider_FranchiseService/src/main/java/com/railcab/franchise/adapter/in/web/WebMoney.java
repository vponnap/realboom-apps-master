package com.railcab.franchise.adapter.in.web;

import java.math.BigDecimal;

import com.railcab.franchise.common.money.Money;
import com.railcab.franchise.common.money.MoneyDefaults;
import com.railcab.franchise.domain.FranchiseException;

/**
 * Maps between the API's amounts ({@link Money}, {@code {code, value}}) and the amounts the use cases take (a {@code BigDecimal}
 * plus, where a rule has one, its currency). An amount in another currency than the one it belongs to is refused (400), never
 * converted or relabelled.
 */
final class WebMoney {

    private WebMoney() {
    }

    /** The amount of a possibly missing {@code Money}. */
    static BigDecimal value(Money money) {
        return Money.valueOf(money);
    }

    /**
     * The amount of {@code money}, which must be in {@code currency}; null when it is missing.
     *
     * @throws FranchiseException INVALID when it is in another currency
     */
    static BigDecimal valueIn(Money money, String currency, String field) {
        if (money == null) {
            return null;
        }
        if (currency != null && !money.code().equalsIgnoreCase(currency.trim())) {
            throw FranchiseException.invalid(field + " must be in " + currency.trim().toUpperCase(java.util.Locale.ROOT) + ", not "
                    + money.code());
        }
        return money.value();
    }

    /**
     * The amount of {@code money} kept in the deployment currency ({@code franchise.currency}), as commission and referral plans are.
     *
     * @throws FranchiseException INVALID when it is in another currency
     */
    static BigDecimal deploymentValue(Money money, String field) {
        return valueIn(money, MoneyDefaults.currency(), field);
    }

    /**
     * The currency of a rule that may name one and carries amounts: the named one (every amount must be in it), else the one
     * currency of its amounts, else null (the use case's default).
     *
     * @throws FranchiseException INVALID when the amounts are in different currencies, or not in the named one
     */
    static String ruleCurrency(String named, Money... amounts) {
        String currency = named == null || named.isBlank() ? null : named.trim().toUpperCase(java.util.Locale.ROOT);
        for (Money amount : amounts) {
            if (amount == null) {
                continue;
            }
            if (currency == null) {
                currency = amount.code();
            } else if (!currency.equalsIgnoreCase(amount.code())) {
                throw FranchiseException.invalid("Every amount must be in " + currency + ", not " + amount.code());
            }
        }
        return currency;
    }

    /** A stored amount on the wire, in its stored currency (the deployment currency when none is stored); null stays null. */
    static Money money(BigDecimal value, String currency) {
        return Money.ofNullable(value, currency == null || currency.isBlank() ? MoneyDefaults.currency() : currency);
    }
}
