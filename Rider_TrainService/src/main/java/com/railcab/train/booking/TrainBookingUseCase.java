package com.railcab.train.booking;

import com.railcab.train.booking.dto.InitiateBookingResponse;
import com.railcab.train.booking.dto.TrainBookingFareRequest;
import com.railcab.train.booking.dto.TrainBookingPaymentVerifyRequest;
import com.railcab.train.booking.dto.TrainBookingPaymentVerifyResponse;
import com.railcab.train.booking.dto.ValidateFareResponse;
import com.railcab.train.booking.dto.WebviewLinkResponse;

import java.util.List;
import java.util.Map;

/**
 * Booking lifecycle up to the IRCTC hand-off: fare validation, initiation with payment order, payment
 * verification, the signed web view link and the user's ticket list / detail. Every operation is scoped
 * to the calling user: a booking belonging to someone else behaves exactly like a missing one (404).
 */
public interface TrainBookingUseCase {

    /**
     * Quotes the fare for a journey.
     *
     * @param input caller and request
     * @return the quote
     */
    ValidateFareOutput validateFare(ValidateFareInput input);

    /**
     * Creates (or resumes) a booking and its payment order. Idempotent per user and client transaction id.
     *
     * @param input caller and request
     * @return the booking reference and payment order
     */
    InitiateOutput initiate(InitiateInput input);

    /**
     * Confirms the payment of a booking against Razorpay and marks it PAID.
     *
     * @param input caller, booking and checkout result
     * @return the payment status
     */
    VerifyPaymentOutput verifyPayment(VerifyPaymentInput input);

    /**
     * Lists the caller's bookings.
     *
     * @param input caller, tab and page
     * @return the page of list items
     */
    ListOutput list(ListInput input);

    /**
     * Shows one of the caller's bookings.
     *
     * @param input caller and booking reference
     * @return the detail view
     */
    DetailOutput detail(DetailInput input);

    /**
     * Returns the signed web view link of a paid, not yet ticketed booking.
     *
     * @param input caller and booking reference
     * @return the link
     */
    WebviewLinkOutput webviewLink(WebviewLinkInput input);

    /** Input of {@link #validateFare}. */
    record ValidateFareInput(String userId, TrainBookingFareRequest request) {
    }

    /** Output of {@link #validateFare}. */
    record ValidateFareOutput(ValidateFareResponse fare) {
    }

    /** Input of {@link #initiate}. */
    record InitiateInput(String userId, TrainBookingFareRequest request) {
    }

    /** Output of {@link #initiate}. */
    record InitiateOutput(InitiateBookingResponse booking) {
    }

    /** Input of {@link #verifyPayment}; {@code bookingRef} is the booking id or client transaction id. */
    record VerifyPaymentInput(String userId, String bookingRef, TrainBookingPaymentVerifyRequest request) {
    }

    /** Output of {@link #verifyPayment}. */
    record VerifyPaymentOutput(TrainBookingPaymentVerifyResponse result) {
    }

    /** Input of {@link #list}; page is zero-based. */
    record ListInput(String userId, String tab, int page, int size) {
    }

    /** Output of {@link #list}. */
    record ListOutput(List<Map<String, Object>> bookings) {
    }

    /** Input of {@link #detail}. */
    record DetailInput(String userId, String bookingRef) {
    }

    /** Output of {@link #detail}. */
    record DetailOutput(Map<String, Object> booking) {
    }

    /** Input of {@link #webviewLink}. */
    record WebviewLinkInput(String userId, String bookingRef) {
    }

    /** Output of {@link #webviewLink}. */
    record WebviewLinkOutput(WebviewLinkResponse link) {
    }
}
