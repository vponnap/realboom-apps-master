package com.rider.dispatchservice.dispatch.relay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.dispatch.service.DispatchConstants;
import com.rider.dispatchservice.dispatch.service.DriverOfferPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Publishes driver offer events on the Redis channel that Rider_RideService relays to STOMP clients
 * ({@code WebSocketRelayListener}), so the driver app sees offers live on topic
 * {@code /topic/drivers/{driverId}/offers}. Runs after the surrounding transaction commits (so a
 * driver can never receive an offer that was rolled back) and never throws: a Redis failure only
 * logs a warning, same philosophy as the NMS notifications.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RedisDriverOfferPublisher implements DriverOfferPublisher {

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    @Override
    public void rideOffered(String rideId, RideDetails ride, String driverId, Instant expiresAt, Integer ttlSeconds) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("event", DispatchConstants.WS_EVENT_RIDE_OFFER);
        p.put("id", rideId);
        p.put("customerId", ride.getCustomerId());
        p.put("pickupAddress", ride.getPickupAddress());
        p.put("dropAddress", ride.getDropAddress());
        p.put("pickupLat", ride.getPickupLat());
        p.put("pickupLng", ride.getPickupLng());
        p.put("dropLat", ride.getDropLat());
        p.put("dropLng", ride.getDropLng());
        // {code, value} (money stage 3): the driver app reads the object, or the legacy number from an older build.
        p.put("estimatedFare", ride.getEstimatedFare());
        p.put("distanceKm", ride.getDistanceKm());
        p.put("paymentMethod", ride.getPaymentMethod());
        p.put("vehicleType", ride.getVehicleType());
        if (ttlSeconds != null) {
            p.put(DispatchConstants.OFFER_FIELD_TTL_SECONDS, ttlSeconds);
        }
        if (expiresAt != null) {
            p.put(DispatchConstants.OFFER_FIELD_EXPIRES_AT, expiresAt.toString());
        }
        publish(driverId, p);
    }

    @Override
    public void offerExpired(String rideId, String driverId) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("event", DispatchConstants.WS_EVENT_OFFER_EXPIRED);
        p.put("rideId", rideId);
        publish(driverId, p);
    }

    @Override
    public void rideTaken(String rideId, String driverId) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("event", DispatchConstants.WS_EVENT_RIDE_TAKEN);
        p.put("rideId", rideId);
        publish(driverId, p);
    }

    @Override
    public void rideCancelled(String rideId, String driverId, String reason) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("event", DispatchConstants.WS_EVENT_RIDE_CANCELLED_BY_USER);
        p.put("rideId", rideId);
        if (reason != null) {
            p.put("reason", reason);
        }
        publish(driverId, p);
    }

    private void publish(String driverId, Map<String, Object> payload) {
        try {
            String destination = DispatchConstants.WS_DRIVER_OFFERS_DESTINATION_PREFIX + driverId
                    + DispatchConstants.WS_DRIVER_OFFERS_DESTINATION_SUFFIX;
            String envelope = objectMapper.writeValueAsString(Map.of(
                    DispatchConstants.WS_ENVELOPE_DESTINATION, destination,
                    DispatchConstants.WS_ENVELOPE_PAYLOAD_JSON, objectMapper.writeValueAsString(payload)));
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        send(driverId, envelope);
                    }
                });
            } else {
                send(driverId, envelope);
            }
        } catch (Exception e) {
            log.warn("Could not publish live offer event for driver {}: {}", driverId, e.getMessage());
        }
    }

    private void send(String driverId, String envelope) {
        try {
            redis.convertAndSend(DispatchConstants.WS_RELAY_CHANNEL, envelope);
        } catch (Exception e) {
            log.warn("Could not publish live offer event for driver {}: {}", driverId, e.getMessage());
        }
    }
}
