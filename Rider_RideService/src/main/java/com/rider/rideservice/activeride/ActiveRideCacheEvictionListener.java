package com.rider.rideservice.activeride;

import com.rider.rideservice.events.RideLifecycleEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Clears the active-ride cache on every ride lifecycle change: the ride's snapshot, and the active-ride entry of every
 * driver the event names (its driver, and the {@code driverId}/{@code previousDriverId} of an assignment or
 * reassignment). Runs after the change commits, so a reader cannot re-cache the old state from a not-yet-committed
 * transaction; without a transaction it runs straight away.
 */
@Component
@RequiredArgsConstructor
public class ActiveRideCacheEvictionListener {

    private final ActiveRideLookupService lookupService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onLifecycleEvent(RideLifecycleEvent event) {
        List<String> drivers = new ArrayList<>();
        drivers.add(event.getDriverId());
        Map<String, Object> metadata = event.getMetadata();
        if (metadata != null) {
            addIfText(drivers, metadata.get(ActiveRideConstants.METADATA_DRIVER_ID));
            addIfText(drivers, metadata.get(ActiveRideConstants.METADATA_PREVIOUS_DRIVER_ID));
        }
        lookupService.evict(event.getRideId(), drivers);
    }

    private static void addIfText(List<String> drivers, Object value) {
        if (value != null && !value.toString().isBlank()) {
            drivers.add(value.toString());
        }
    }
}
