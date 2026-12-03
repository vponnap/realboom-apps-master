package com.rider.rideservice.trip;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import com.rider.rideservice.shared.exception.RideRuleException;
import org.springframework.http.HttpStatus;

/**
 * Who may act on a ride, from the caller's token only (never the body). Pure checks that throw the 403 of the contract.
 */
public final class RideParticipants {

    private RideParticipants() {
    }

    /** True when the caller is a driver and the ride's assigned driver. */
    public static boolean isAssignedDriver(RideRequestEntity ride, AuthPrincipal principal) {
        return principal != null && principal.isDriver() && principal.userId() != null
                && principal.userId().equals(ride.getDriverId());
    }

    /** True when the caller is a customer and the one who booked the ride. */
    public static boolean isRideCustomer(RideRequestEntity ride, AuthPrincipal principal) {
        return principal != null && principal.isCustomer() && principal.userId() != null
                && principal.userId().equals(ride.getCustomerId());
    }

    /** @throws RideRuleException 403 {@code RIDE_NOT_ASSIGNED_DRIVER} unless the caller is the ride's assigned driver */
    public static void requireAssignedDriver(RideRequestEntity ride, AuthPrincipal principal) {
        if (!isAssignedDriver(ride, principal)) {
            throw new RideRuleException(HttpStatus.FORBIDDEN, RideErrorCodes.RIDE_NOT_ASSIGNED_DRIVER,
                    "Only the driver assigned to this ride can do this.");
        }
    }

    /** @throws RideRuleException 403 {@code RIDE_NOT_RIDE_CUSTOMER} unless the caller is the customer of the ride */
    public static void requireRideCustomer(RideRequestEntity ride, AuthPrincipal principal) {
        if (!isRideCustomer(ride, principal)) {
            throw new RideRuleException(HttpStatus.FORBIDDEN, RideErrorCodes.RIDE_NOT_RIDE_CUSTOMER,
                    "Only the rider of this ride can do this.");
        }
    }
}
