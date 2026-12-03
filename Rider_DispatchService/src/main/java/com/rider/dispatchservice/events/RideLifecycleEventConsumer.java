package com.rider.dispatchservice.events;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.dispatchservice.client.RideServiceClient;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.dispatch.service.DispatchConstants;
import com.rider.dispatchservice.dispatch.service.DispatchService;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.service.DriverCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Frees drivers when a ride reaches a final status. Accepting a ride makes the driver BUSY, and nothing else
 * ever moves a BUSY driver back, so a ride that ended (completed, cancelled, expired) left the driver BUSY and
 * never eligible for another offer. Drivers who only hold an unanswered offer on the ride are withdrawn and freed
 * too. Only BUSY and OFFERED drivers change, so replays and unrelated events are no-ops.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RideLifecycleEventConsumer {

    private final DispatchService dispatchService;
    private final RideServiceClient rideServiceClient;
    private final DriverRepository driverRepository;
    private final DriverCacheService driverCacheService;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    /**
     * Handles one ride-lifecycle event.
     *
     * @param message the JSON event published by Rider_RideService
     * @throws Exception when the message cannot be read or Rider_RideService cannot be asked (retried, then dead-lettered)
     */
    @Transactional
    @KafkaListener(topics = DispatchConstants.RIDE_LIFECYCLE_TOPIC, groupId = EventConstants.RIDE_LIFECYCLE_GROUP_ID)
    public void onRideLifecycle(String message) throws Exception {
        JsonNode json = objectMapper.readTree(message);
        String toStatus = json.path("toStatus").asText("");
        if (!DispatchConstants.RIDE_STATUSES_RELEASING_DRIVER.contains(toStatus)) {
            return;
        }
        String rideId = json.path("rideId").asText("");
        if (rideId.isBlank()) {
            return;
        }
        String eventId = json.path("eventId").asText(EventConstants.LEGACY_RIDE_LIFECYCLE_EVENT_PREFIX + rideId + ":" + toStatus);
        if (jdbc.update("INSERT INTO integration_inbox(event_id) VALUES (?) ON CONFLICT DO NOTHING", eventId) == 0) {
            return;
        }
        // Drivers who were only offered the ride (not yet accepted) are freed and told it is gone.
        dispatchService.closeOffersForEndedRide(rideId, toStatus);
        String driverId = driverOf(json, rideId);
        if (driverId == null || driverId.isBlank()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (driverRepository.transitionStatus(driverId, DriverStatus.BUSY, DriverStatus.AVAILABLE, now) == 1) {
            driverRepository.findById(driverId).ifPresent(driverCacheService::put);
            log.info("Driver {} released to AVAILABLE: ride {} reached {}", driverId, rideId, toStatus);
        }
    }

    /** The driver named on the event; an event without one (older publisher, or none known) is looked up on the ride. */
    private String driverOf(JsonNode json, String rideId) {
        String driverId = json.path(EventConstants.EVENT_FIELD_DRIVER_ID).asText("");
        if (!driverId.isBlank()) {
            return driverId;
        }
        RideDetails ride = rideServiceClient.getRide(rideId);
        return ride == null ? null : ride.getDriverId();
    }
}
