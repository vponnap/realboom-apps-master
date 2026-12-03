package com.rider.rideservice.controller;


import com.rider.rideservice.shared.DefaultCurrency;
import com.rider.rideservice.dto.RideSplitResponse;
import com.rider.rideservice.service.RideSplitService;
import com.rider.rideservice.service.RideSplitUnavailableException;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * Service-authenticated fare split of a finished ride, for Rider_PaymentService's driver payment record. Scoped to the
 * caller's organization (X-Tenant-Id); the split is fixed on first read, so every reader gets the same one.
 */
@RestController
@RequestMapping("/api/v1/internal/rides")
@RequiredArgsConstructor
public class InternalRideSplitController {

    private final RideSplitService splits;
    /** Currency of the split's amounts (the deployment's ride currency, {@code rider.ride.currency}). */
    private final DefaultCurrency currency;

    /**
     * 404 for an unknown ride, one of another organization, or one whose trip is not over yet. 409 while the split cannot be
     * decided (no commission plan in force, or the ride has no organization): the caller keeps its record pending and asks again
     * later; it never substitutes a fee of its own.
     */
    @GetMapping("/{rideId}/split")
    public RideSplitResponse split(@PathVariable String rideId) {
        try {
            return splits.splitOf(rideId)
                    .map(split -> RideSplitResponse.of(rideId, split, currency.currency()))
                    .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "No finished ride " + rideId));
        } catch (RideSplitUnavailableException e) {
            throw new ResponseStatusException(CONFLICT, "Fare split of ride " + rideId + " not decided yet: " + e.reason());
        }
    }
}
