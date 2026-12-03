package com.rider.onboardingservice.exception;

/** General-purpose 400-mapped domain exception, mirroring Rider_PricingService's PricingException pattern. */
public class OnboardingException extends RuntimeException {
    public OnboardingException(String message) {
        super(message);
    }
}
