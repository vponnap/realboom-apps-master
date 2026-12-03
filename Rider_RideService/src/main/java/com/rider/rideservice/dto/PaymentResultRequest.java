package com.rider.rideservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import com.rider.rideservice.shared.Money;

/**
 * Body for POST /rides/{rideId}/payment-result — called by the Payment service.
 * status: COMPLETED | FAILED
 */
public record PaymentResultRequest(
        @NotBlank String status,
        String paymentId,
        @NotNull Money finalAmount
) {}
