package com.rider.onboardingservice.vehicletype.domain;

/**
 * One vehicle type a driver may register with: its catalogue code (what is stored as the answer), the name shown on the
 * form and how many passengers it seats. Owned by Rider_ConfigService; onboarding only reads it.
 *
 * @param code              upper-case catalogue code, e.g. {@code CAB_ECONOMY}
 * @param name              display name, e.g. {@code Cab Economy}; the code when Config sent none
 * @param passengerCapacity passengers it seats; 0 when not known
 */
public record VehicleTypeOption(String code, String name, int passengerCapacity) {
}
