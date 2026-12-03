package com.railcab.train.admin.booking.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;

/** One labelled line of the price breakdown; {@code subItem} marks an indented line. */
public record PriceBreakdownItem(String label, Money price, Boolean subItem) {
}
