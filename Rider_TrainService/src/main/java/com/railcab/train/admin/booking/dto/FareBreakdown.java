package com.railcab.train.admin.booking.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;

/** Money breakdown of a booking as the admin screens show it (rupees). */
public record FareBreakdown(Money ticketFare, Money irctcConvenienceFee, Money irctcTotal,
                            Money paymentFee, Money paymentFeeGst, BigDecimal paymentFeePct,
                            Money platformCommission, Money platformGst) {
}
