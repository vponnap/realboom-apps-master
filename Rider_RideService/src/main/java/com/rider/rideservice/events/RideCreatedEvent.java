package com.rider.rideservice.events;

/**
 * Published to Kafka topic {@code ride-created} by {@code RideService#startSearch} in place of
 * the old synchronous {@code DispatchServiceClient.startSearch} REST call — decouples ride
 * creation from Dispatch's own availability/latency (see Rider_DispatchService's
 * {@code RideCreatedEventConsumer}, which mirrors this record's field names exactly for
 * Jackson deserialization).
 * <p>
 * {@code radiusKm} is always null from this producer — Dispatch's own search-radius escalation
 * (5/10/20 km) is preserved exactly as it behaves today; this event only replaces the transport,
 * not the search policy. If the event is never consumed (broker down, Dispatch down), the ride
 * simply times out via {@code StaleSearchScheduler} same as any other unmatched search — no new
 * failure mode is introduced.
 * <p>
 * {@code tenantId} is the organization of the ride (null for legacy rides); Dispatch stamps its search and limits driver
 * candidates with it, because the consumer has no caller to take the organization from.
 * <p>
 * {@code cityCode} is the operating city of the pickup point resolved at booking (null when unknown or for older
 * events); Dispatch then reads its per-city settings with it, or resolves the city itself when it is absent.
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
