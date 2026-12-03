package com.railcab.train.cancellation.dto;

import com.railcab.train.common.money.Money;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

/**
 * Cancellation-charge enquiry. Two modes: a live booking ({@code bookingId} or {@code clientTransactionId},
 * plus {@code psgnToken}) is priced from the stored booking; otherwise the fare fields give a pre-booking
 * estimate (which needs {@code totalFare}, {@code journeyDate}, {@code departureTime} and {@code jClass}).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Cancellation charge enquiry for a live booking or a pre-booking estimate.")
public record CancellationChargesRequest(
        @Schema(description = "Booking id (live mode).") Long bookingId,
        @Schema(description = "Client transaction id of the booking (live mode, alternative to bookingId).")
        String clientTransactionId,
        @Schema(description = "Six Y/N flags, one per passenger position, e.g. YNNNNN (live mode).", example = "YNNNNN")
        @Pattern(regexp = "^[YN]{6}$", message = "psgnToken must be exactly 6 characters of Y or N") String psgnToken,
        @Schema(description = "Estimate mode: ticket fare.") Money totalFare,
        Money baseFare,
        Money fare,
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
        Money travelInsuranceServiceTax,
        Money agentServiceCharge,
        Money paymentFee,
        Money paymentFeeGst,
        Money paidAmount,
        @Schema(description = "Estimate mode: journey date as yyyyMMdd.", example = "20261020") String journeyDate,
        @Schema(description = "Estimate mode: departure time H:mm (IST).", example = "17:30") String departureTime,
        @Schema(description = "Estimate mode: journey class.", example = "3A") String jClass,
        @Schema(description = "Estimate mode: quota; TQ is Tatkal.", example = "GN") String jQuota) {
}
