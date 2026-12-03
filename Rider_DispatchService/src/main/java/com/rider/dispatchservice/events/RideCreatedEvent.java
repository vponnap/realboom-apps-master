package com.rider.dispatchservice.events;

/**
 * Mirrors Rider_RideService's {@code com.rider.rideservice.events.RideCreatedEvent} field-for-
 * field — Jackson matches JSON properties by name against this record's canonical-constructor
 * parameter names (requires the {@code -parameters} compiler flag, already set repo-wide), so
 * the two must stay in lockstep. Published to Kafka topic {@code ride-created} in place of the
 * old synchronous {@code POST /dispatch/rides/{rideId}/search} call.
 * <p>
 * {@code tenantId} is the organization of the ride (null for legacy rides); Dispatch stamps its search and limits driver
 * candidates with it, because the consumer has no caller to take the organization from. {@code cityCode} is the
 * operating city of the pickup (null when outside every city or for older events); when absent Dispatch finds it from
 * the pickup point.
 */
public record RideCreatedEvent(
        String rideId,
        Double pickupLat,
        Double pickupLng,
        String vehicleType,
        Double radiusKm,
        String customerId,
        String tenantId,
        String cityCode
) {
}
