package com.railcab.franchise.domain.fee;

import java.math.BigDecimal;

/**
 * A fee split into GST and the rest.
 *
 * @param stated the value the fee states after the caps (the fixed amount, or the percentage of the base), before the GST split
 * @param net    the taxable amount
 * @param gst    the GST part (zero when it does not apply)
 * @param gross  what is payable: {@code net + gst}
 */
public record FeeBreakdown(BigDecimal stated, BigDecimal net, BigDecimal gst, BigDecimal gross) {
}
