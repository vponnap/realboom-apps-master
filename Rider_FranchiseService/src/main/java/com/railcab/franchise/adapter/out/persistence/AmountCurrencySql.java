package com.railcab.franchise.adapter.out.persistence;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import java.math.BigDecimal;

/**
 * The currency written next to each amount of a row (the {@code <column>_currency} columns of V14): set only where the amount is
 * set, so the two stay together as the table's checks require.
 */
final class AmountCurrencySql {

    /** Parameter names of the three amount currencies. */
    static final String FIXED = "fixedCur";
    static final String MIN = "minCur";
    static final String MAX = "maxCur";

    private AmountCurrencySql() {
    }

    /** The currency of one amount: {@code currency} when the amount is set, otherwise none. */
    static String of(BigDecimal amount, String currency) {
        return amount == null ? null : currency;
    }

    /** Adds the currencies of a fixed, a minimum and a maximum amount to the statement's parameters. */
    static MapSqlParameterSource add(MapSqlParameterSource params, String currency, BigDecimal fixed, BigDecimal min, BigDecimal max) {
        return params.addValue(FIXED, of(fixed, currency)).addValue(MIN, of(min, currency)).addValue(MAX, of(max, currency));
    }
}
