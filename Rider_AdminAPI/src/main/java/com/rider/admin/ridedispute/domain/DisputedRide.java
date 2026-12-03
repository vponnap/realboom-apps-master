package com.rider.admin.ridedispute.domain;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A ride in the dispute queue: the fields ops need to judge an early drop (where it was asked to end, where it
 * really ended, what was charged and how it is paid). RideService holds only ids for the customer and driver.
 */
public record DisputedRide(
        String id,
        String status,
        String cityCode,
        String vehicleType,
        String customerId,
        String driverId,
        String pickupAddress,
        String dropAddress,
        Double pickupLat,
        Double pickupLng,
        Double dropLat,
        Double dropLng,
        Double actualDropLat,
        Double actualDropLng,
        BigDecimal estimatedFare,
        BigDecimal finalFare,
        BigDecimal waitingCharge,
        /** Currency (ISO 4217) of the three amounts above. */
        String currency,
        String paymentMethod,
        String paymentStatus,
        String disputeStatus,
        String disputeReason,
        Instant disputeOpenedAt,
        Instant disputeResolvedAt,
        String disputeResolvedBy,
        String disputeNote,
        Instant earlyDropRequestedAt,
        Instant createdAt,
        Instant arrivedAtPickupAt,
        Instant startedAt,
        Instant completedAt) {
}
