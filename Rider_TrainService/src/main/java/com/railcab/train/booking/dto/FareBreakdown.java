package com.railcab.train.booking.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;

/** The raw IRCTC fare components, passed through in the validate-fare response. All amounts in rupees. */
public record FareBreakdown(
        Money fare,
        Money baseFare,
        Money totalFare,
        Money tatkalFare,
        Money superfastCharge,
        Money fuelAmount,
        Money reservationCharge,
        Money cateringCharge,
        Money otherCharge,
        Money totalConcession,
        Money serviceTax,
        Money wpServiceCharge,
        Money wpServiceTax,
        Money travelInsuranceCharge,
        Money travelInsuranceServiceTax) {
}
