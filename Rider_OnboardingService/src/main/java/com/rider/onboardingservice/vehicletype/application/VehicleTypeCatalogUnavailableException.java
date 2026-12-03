package com.rider.onboardingservice.vehicletype.application;

/**
 * The vehicle types cannot be given: Config gave no usable answer and no earlier list is held for the organization. Answered
 * with 503 and {@link VehicleTypeOptionsConstants#MSG_UNAVAILABLE}, never with an empty list.
 */
public class VehicleTypeCatalogUnavailableException extends RuntimeException {

    public VehicleTypeCatalogUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
