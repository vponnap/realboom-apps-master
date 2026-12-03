package com.railcab.train.booking.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Checkout result reported by the app. {@code razorpayOrderId} is accepted for compatibility with
 * older apps but is ignored: the order id stored on the booking is the only one ever used.
 *
 * @param razorpayOrderId   ignored
 * @param razorpayPaymentId the payment id from checkout
 * @param razorpaySignature the checkout signature
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TrainBookingPaymentVerifyRequest(
        @Size(max = 100) String razorpayOrderId,
        @NotBlank @Size(max = 100) String razorpayPaymentId,
        @NotBlank @Size(max = 200) String razorpaySignature) {
}
