package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.dto.StaleDriverOutcome;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/** Takes heartbeat-lost drivers offline without ever touching drivers who are busy with a ride. */
@Service
@RequiredArgsConstructor
@Slf4j
public class DriverPresenceService {

    private final DriverRepository driverRepository;
    private final DriverCacheService driverCacheService;
    private final Clock clock;
    private final DriverOnlineTimeService onlineTimeService;

    /**
     * Marks the driver OFFLINE only if they are currently AVAILABLE (atomic compare-and-set).
     * OFFERED, BUSY and ON_TRIP drivers are left as they are.
     *
     * @param driverId the silent driver
     * @return what happened
     */
    @Transactional
    public StaleDriverOutcome markOfflineIfAvailable(String driverId) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (driverRepository.transitionStatus(driverId, DriverStatus.AVAILABLE, DriverStatus.OFFLINE, now) == 1) {
            driverRepository.findById(driverId).ifPresent(driverCacheService::put);
            onlineTimeService.recordTransition(driverId, true, false);
            log.info("Driver {} marked OFFLINE after heartbeat loss", driverId);
            return StaleDriverOutcome.MARKED_OFFLINE;
        }
        Optional<DriverEntity> driver = driverRepository.findById(driverId);
        if (driver.isEmpty()) {
            return StaleDriverOutcome.UNKNOWN;
        }
        DriverStatus status = driver.get().getStatus();
        return status == DriverStatus.OFFLINE || status == DriverStatus.SUSPENDED
                ? StaleDriverOutcome.ALREADY_OFFLINE : StaleDriverOutcome.ACTIVE;
    }
}
