package com.railcab.train.booking.dto;

/**
 * Response of {@code initiate}.
 *
 * @param bookingId              internal booking id, usable in the {@code /{id}} endpoints (new)
 * @param clientTransactionId    the booking reference
 * @param razorpayOrderId        the payment order the app opens checkout with
 * @param razorpayKeyId          public Razorpay key id
 * @param aadhaarOTPBasedBooking whether an Aadhaar OTP must be verified before the web view
 * @param amountDetails          server-computed amounts
 * @param avlFareResponse        IRCTC fare response as plain JSON types
 */
public record InitiateBookingResponse(
        Long bookingId,
        String clientTransactionId,
        String razorpayOrderId,
        String razorpayKeyId,
        boolean aadhaarOTPBasedBooking,
        AmountDetails amountDetails,
        Object avlFareResponse) {
}
