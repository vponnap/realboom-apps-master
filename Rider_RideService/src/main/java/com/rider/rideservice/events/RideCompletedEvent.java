package com.rider.rideservice.events;

import com.rider.rideservice.shared.Money;
import java.time.LocalDateTime;

/**
 * Published to Kafka topic {@code ride-completed} (through the transactional outbox, so a completion that rolls back publishes
 * nothing) when a trip ends: the sale earnings are posted from (docs/OPERATING_MODEL_DESIGN.md, sections 4 and 6). It carries
 * the operator fixed at booking, never looked up again.
 *
 * @param saleId       stable id of the sale ({@code ride-completed:<rideId>}): a consumer posts each ride once, keyed by it,
 *                     whatever the message's own {@code eventId}
 * @param tenantId     the ride's organization (null for legacy rides)
 * @param operatorType ORGANIZATION or FRANCHISE, null when the operator was not decided at booking
 * @param operatorId   the organization id or the franchise id, null with {@code operatorType}
 * @param finalFare    the fare the trip ended with (falls back to the estimate), {code, value} in the ride's currency
 */
public record RideCompletedEvent(
        String saleId,
        String rideId,
        String tenantId,
        String cityCode,
        String operatorType,
        String operatorId,
        String customerId,
        String driverId,
        String vehicleType,
        Money finalFare,
        LocalDateTime completedAt
) {
}
