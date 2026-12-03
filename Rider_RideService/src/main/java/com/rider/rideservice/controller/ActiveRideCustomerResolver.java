package com.rider.rideservice.controller;

import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.security.SecurityConstants;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

/**
 * Whose active ride {@code GET /api/v1/ride/rides/active} answers for (docs/RIDE_FLOW_FIXES_2026-11.md section 4): the
 * backend service identity (service token) names the customer in {@code customerId}; every signed-in user (a customer,
 * or anyone else) gets their own id from the token and the parameter is ignored, so nobody can probe another
 * customer's rides.
 */
final class ActiveRideCustomerResolver {

    private ActiveRideCustomerResolver() {
    }

    /**
     * @throws ResponseStatusException 401 without a caller, 400 when the service identity sends no {@code customerId}
     */
    static String customerId(AuthPrincipal principal, String requestedCustomerId) {
        if (principal == null || principal.userId() == null) {
            throw new ResponseStatusException(UNAUTHORIZED, "Authentication required.");
        }
        // Only the identity ServiceAuthenticationFilter sets from the service token: a user JWT can carry any role code
        // (an organization admin could create a role called SERVICE), but never the internal service principal id.
        if (SecurityConstants.SERVICE_PRINCIPAL.equals(principal.userId())
                && SecurityConstants.SERVICE_ROLE.equals(principal.role())) {
            if (requestedCustomerId == null || requestedCustomerId.isBlank()) {
                throw new ResponseStatusException(BAD_REQUEST, "customerId is required");
            }
            return requestedCustomerId.trim();
        }
        return principal.userId();
    }
}
