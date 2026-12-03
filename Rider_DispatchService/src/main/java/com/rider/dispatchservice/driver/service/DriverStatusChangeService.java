package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.dto.DriverResponse;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.shared.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * A driver's own status change. Going online from offline first passes the subscription check ({@link DriverSubscriptionGate}),
 * outside any transaction (it may call Rider_FranchiseService); the change itself is then stored by
 * {@link DriverProfileService#updateStatus}. Changes between online states (a ride starting or ending) and going offline are never
 * checked.
 */
@Service
@RequiredArgsConstructor
public class DriverStatusChangeService {

    private final DriverRepository driverRepository;
    private final DriverProfileService driverProfileService;
    private final DriverSubscriptionGate subscriptionGate;

    public DriverResponse change(String driverId, DriverStatus newStatus) {
        DriverEntity driver = driverRepository.findById(driverId)
                .orElseThrow(() -> new NotFoundException("Driver not found: " + driverId));
        boolean wasOnline = Boolean.TRUE.equals(driver.getIsDriverOnline());
        boolean goingOnline = newStatus != DriverStatus.OFFLINE && newStatus != DriverStatus.SUSPENDED;
        if (!wasOnline && goingOnline) {
            subscriptionGate.checkGoOnline(driver);
        }
        return driverProfileService.updateStatus(driverId, newStatus);
    }
}
