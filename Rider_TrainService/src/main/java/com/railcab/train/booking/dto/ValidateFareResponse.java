package com.railcab.train.booking.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;
import java.util.List;

/**
 * Response of {@code validate-fare}; field names match the Aditya API. {@code raw} is the IRCTC
 * response converted to plain JSON types.
 */
public record ValidateFareResponse(
        Money totalAmount,
        Money ticketFare,
        Money irctcConvenienceFee,
        Money agentServiceCharge,
        Money paymentFee,
        Money paymentFeeGst,
        BigDecimal paymentFeePct,
        Money paidAmount,
        boolean aadhaarOTPRequired,
        List<PriceBreakdownItem> priceBreakdown,
        BigDecimal chargesPercent,
        Money cancellationCharges,
        Money nonRefundableCharges,
        Money refundableAmount,
        FareBreakdown breakdown,
        Object raw) {
}
