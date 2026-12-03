package com.rider.rideservice.service;

import com.rider.rideservice.activeride.ActiveRideLookupService;
import com.rider.rideservice.activeride.RideAccessSnapshot;
import com.rider.rideservice.client.dto.DriverSummary;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.trip.DriverNearbyRules;
import com.rider.rideservice.websocket.RideEventMessage;
import com.rider.rideservice.websocket.RideEventPublisher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "Driver is near you" (DRIVER_NEARBY, docs/RIDE_FLOW_FIXES_2026-11.md F1). Called by the location relay on every driver
 * ping: the first ping within {@code ride.driverNearby.radiusMeters} of the pickup (per city, default 1000 m) while the
 * driver is on the way sends one STOMP frame and one push (FCM_PUSH, IN_APP) with {@code rideId}, {@code distanceMeters},
 * {@code driverName} and {@code vehicleNumber}.
 * <p>
 * Once per ride, also under concurrent pings and several instances: the alert is claimed with a conditional update of
 * {@code driver_nearby_notified_at} (null -> now) in the same transaction as the outbox row, and only the winner sends.
 * Cheap on the hot path: everything is decided from the cached access snapshot, and the driver's name is looked up only
 * when a ping is inside the radius and the alert was not sent yet. Never fails the relay: any error is logged.
 */
@Service
@Slf4j
public class DriverNearbyService {

    private final RideRequestRepository rideRequestRepository;
    private final RideService rideService;
    private final RideSettings settings;
    private final RideEventPublisher eventPublisher;
    private final ActiveRideLookupService activeRideLookupService;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public DriverNearbyService(RideRequestRepository rideRequestRepository, RideService rideService, RideSettings settings,
                               RideEventPublisher eventPublisher, ActiveRideLookupService activeRideLookupService,
                               Clock clock, PlatformTransactionManager transactionManager) {
        this.rideRequestRepository = rideRequestRepository;
        this.rideService = rideService;
        this.settings = settings;
        this.eventPublisher = eventPublisher;
        this.activeRideLookupService = activeRideLookupService;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * Checks one ping.
     *
     * @return true when this ping sent the alert
     */
    public boolean onDriverPing(RideAccessSnapshot ride, double lat, double lng) {
        try {
            if (ride.driverNearbyNotified() || !DriverNearbyRules.onTheWay(ride.status())) {
                return false;
            }
            int radius = settings.driverNearbyRadiusMeters(ride.cityCode(), ride.tenantId());
            Integer distance = DriverNearbyRules.distanceWithin(lat, lng, ride.pickupLat(), ride.pickupLng(), radius);
            if (distance == null) {
                return false;
            }
            // HTTP call to Dispatch (non-fatal, null on failure), before the transaction.
            DriverSummary driver = rideService.lookupDriverSummary(ride.driverId());
            Boolean sent = transaction.execute(status -> claimAndNotify(ride.rideId(), distance, driver));
            if (Boolean.TRUE.equals(sent)) {
                activeRideLookupService.evict(ride.rideId(), ride.driverId() == null ? List.of() : List.of(ride.driverId()));
                log.info("Ride {} driver nearby ({} m from pickup)", ride.rideId(), distance);
                return true;
            }
            return false;
        } catch (RuntimeException e) {
            log.warn("Driver-nearby check failed for ride {}: {}", ride.rideId(), e.getMessage());
            return false;
        }
    }

    private boolean claimAndNotify(String rideId, int distance, DriverSummary driver) {
        if (rideRequestRepository.claimDriverNearbyNotice(rideId, clock.instant()) == 0) {
            return false; // another ping (or instance) sent it, or the driver already arrived
        }
        RideRequestEntity ride = rideRequestRepository.findById(rideId).orElse(null);
        if (ride == null) {
            return false;
        }
        String driverName = driver != null && driver.name() != null ? driver.name() : "";
        String vehicleNumber = driver != null && driver.vehicleNumber() != null ? driver.vehicleNumber() : "";
        eventPublisher.publish(RideEventMessage.builder().event(RideNotificationConstants.EVENT_DRIVER_NEARBY)
                .rideId(rideId).status(ride.getStatus() != null ? ride.getStatus().name() : null)
                .distanceMeters(distance).driverName(emptyToNull(driverName)).vehicleNumber(emptyToNull(vehicleNumber))
                .build());
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put(RideNotificationConstants.VAR_DISTANCE_METERS, String.valueOf(distance));
        variables.put(RideNotificationConstants.VAR_DRIVER_NAME, driverName);
        variables.put(RideNotificationConstants.VAR_VEHICLE_NUMBER, vehicleNumber);
        rideService.notifyRide(ride, RideNotificationConstants.EVENT_DRIVER_NEARBY, variables,
                RideNotificationConstants.CHANNELS_PUSH_IN_APP);
        return true;
    }

    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
