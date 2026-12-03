package com.rider.rideservice.service;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.websocket.RideEventMessage;

import java.math.BigDecimal;
import java.util.Map;
import java.util.function.Consumer;

/**
 * How a trip ends in {@link RideService#finishTrip}: the normal driver completion and an accepted early drop take the same
 * path (RIDE_COMPLETED, trip history, PAYMENT_PENDING) and differ only in these values.
 *
 * @param event        state-machine event that moves the ride to RIDE_COMPLETED
 * @param actorId      who ended it (driver id, customer id or SYSTEM), for the lifecycle row; null means the driver
 * @param actorRole    the actor's role in the lifecycle row
 * @param finalFare    fare to record; null keeps the ride's current final fare
 * @param metadata     extra lifecycle metadata (position check, early-drop details), may be null
 * @param update       further changes to the ride inside the same lock and save, may be null
 * @param leadingFrame WebSocket frame published just before RIDE_COMPLETED (e.g. EARLY_DROP_ACCEPTED), may be null
 */
public record TripCompletion(String event, String actorId, String actorRole, BigDecimal finalFare,
                             Map<String, Object> metadata, Consumer<RideRequestEntity> update,
                             RideEventMessage leadingFrame) {
}
