package com.railcab.train.booking.dto;

import com.railcab.train.common.money.Money;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;

/**
 * One line of the {@code priceBreakdown} array.
 *
 * @param label   display label
 * @param price   amount in rupees
 * @param subItem true for an informational sub-line; omitted otherwise
 */
public record PriceBreakdownItem(String label, Money price, @JsonInclude(JsonInclude.Include.NON_NULL) Boolean subItem) {

    /** A normal (non-sub) line. */
    public PriceBreakdownItem(String label, Money price) {
        this(label, price, null);
    }
}
