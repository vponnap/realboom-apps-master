package com.rider.pricingservice.exception;

/** Ported from the monolith's shared.exception.BookingException pattern. */
public class PricingException extends RuntimeException {
    public PricingException(String message) {
        super(message);
    }
}
