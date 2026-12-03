package com.railcab.train.booking.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;

/** The {@code amountDetails} object of the initiate response (rupees). */
public record AmountDetails(
        Money totalAmount,
        Money ticketFare,
        Money irctcConvenienceFee,
        Money agentServiceCharge,
        Money paymentFee,
        Money paymentFeeGst,
        BigDecimal paymentFeePct,
        Money paidAmount) {
}
