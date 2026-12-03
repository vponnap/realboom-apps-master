package com.rider.locationservice.location.heartbeat;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.locationservice.config.LocationSettings;
import com.rider.locationservice.location.service.DriverLocationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.OptionalLong;

/**
 * Finds drivers whose last ping is older than the configured threshold and takes them offline.
 * Driver status belongs to Dispatch, so the sweeper asks it to mark the driver OFFLINE only when
 * AVAILABLE; drivers who are OFFERED, BUSY or ON_TRIP are left completely alone (they stay in the
 * geo index and heartbeat set). Silent drivers that end up OFFLINE are removed from the geo index
 * so dispatch stops offering to them. Runs under a Redis lease lock so one instance sweeps at a time.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StaleDriverSweeper {

    private final DriverHeartbeatRepository heartbeatRepository;
    private final DriverStatusGateway statusGateway;
    private final DriverLocationService driverLocationService;
    private final HeartbeatProperties properties;
    private final LocationSettings settings;
    private final Clock clock;

    /** Scheduled entry point; never throws so a Redis or Dispatch outage cannot kill the schedule. */
    @Scheduled(fixedDelayString = "${rider.location.heartbeat.sweep-interval-ms:30000}",
            initialDelayString = "${rider.location.heartbeat.initial-delay-ms:30000}")
    @SchedulerLock(name = "location-stale-driver-sweep", lockAtMostFor = "PT2M", lockAtLeastFor = "PT5S")
    public void scheduledSweep() {
        if (!properties.isEnabled()) {
            return;
        }
        try {
            sweep();
        } catch (RuntimeException e) {
            log.warn("Stale-driver sweep failed: {}", e.getMessage());
        }
    }

    /**
     * Runs one sweep.
     *
     * @return number of drivers removed from the geo index
     */
    public int sweep() {
        long cutoff = clock.millis() - settings.heartbeatStaleAfterSeconds() * 1000L;
        int removed = 0;
        for (String driverId : heartbeatRepository.findSilentSince(cutoff, properties.getBatchLimit())) {
            if (pingedSince(driverId, cutoff)) {
                continue;
            }
            StaleDriverOutcome outcome;
            try {
                outcome = statusGateway.markOfflineIfAvailable(driverId);
            } catch (DownstreamUnavailableException e) {
                // Dispatch is down or shedding load: further per-driver calls would just fail (and add
                // load). Stop this cycle; the remaining drivers stay silent and are retried next sweep.
                log.warn("Stale-driver sweep stopped early: Dispatch unavailable ({}); {} driver(s) removed this cycle",
                        e.reason(), removed);
                break;
            }
            switch (outcome) {
                case MARKED_OFFLINE, ALREADY_OFFLINE, UNKNOWN -> {
                    if (!pingedSince(driverId, cutoff)) {
                        driverLocationService.removeDriver(driverId);
                        removed++;
                        log.info("Silent driver {} removed from geo index (dispatch outcome {})", driverId, outcome);
                    }
                }
                case ACTIVE, UNAVAILABLE -> log.debug("Silent driver {} left untouched (outcome {})", driverId, outcome);
            }
        }
        return removed;
    }

    private boolean pingedSince(String driverId, long cutoff) {
        OptionalLong lastSeen = heartbeatRepository.lastSeen(driverId);
        return lastSeen.isPresent() && lastSeen.getAsLong() > cutoff;
    }
}
